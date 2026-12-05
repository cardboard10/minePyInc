package com.pycraft.vm;

import com.pycraft.vm.PyBytecode.FunctionDef;
import com.pycraft.vm.PyBytecode.Instr;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Cooperative, instruction-budgeted MicroPython bytecode VM.
 * Executes up to N instructions per server tick and yields cleanly on sleep() or budget exhaustion.
 */
public final class PyVM {

    private static final int MAX_STRING_LEN = 65_536;
    private static final int MAX_COLLECTION_SIZE = 4_096;

    @FunctionalInterface
    public interface PyNativeFunc {
        Object call(PyVM vm, List<Object> args);
    }

    public enum State {
        RUNNING, SLEEPING, WAITING_INPUT, FINISHED, ERROR
    }

    public static final class PyClass {
        public final String name;
        public final Map<String, Object> attrs;

        public PyClass(String name, Map<String, Object> attrs) {
            this.name = name;
            this.attrs = attrs;
        }

        @Override
        public String toString() {
            return "<class '" + name + "'>";
        }
    }

    public static final class PyInstance {
        public final PyClass cls;
        public final Map<String, Object> fields = new LinkedHashMap<>();

        public PyInstance(PyClass cls) {
            this.cls = cls;
        }

        @Override
        public String toString() {
            return "<" + cls.name + " object>";
        }
    }

    public record PyFunction(FunctionDef def, List<Object> defaults) {}

    private record BoundMethod(PyInstance self, PyFunction fn) {}

    private record TryHandler(int frameDepth, int stackDepth, int catchIp) {}

    private static final class Frame {
        final List<Instr> code;
        final Map<String, Object> locals;
        final boolean isGlobal;
        int ip = 0;

        Frame(List<Instr> code, Map<String, Object> locals, boolean isGlobal) {
            this.code = code;
            this.locals = locals;
            this.isGlobal = isGlobal;
        }
    }

    private final Map<String, Object> globals = new HashMap<>();
    private final Map<String, Map<String, Object>> modules = new HashMap<>();
    private final Deque<Frame> frames = new ArrayDeque<>();
    private final Deque<TryHandler> tryHandlers = new ArrayDeque<>();
    private final List<Object> stack = new ArrayList<>();
    private final Consumer<String> output;
    private java.util.function.Function<String, String> moduleLoader;

    public void setModuleLoader(java.util.function.Function<String, String> moduleLoader) {
        this.moduleLoader = moduleLoader;
    }

    private void push(Object v) { stack.add(v); }
    private Object pop() { return stack.remove(stack.size() - 1); }
    private Object peek() { return stack.get(stack.size() - 1); }

    private State state = State.RUNNING;
    private int sleepTicks = 0;
    private String errorMessage;

    public void setGlobal(String name, Object value) {
        globals.put(name, value);
    }

    public void provideInput(String value) {
        if (state == State.WAITING_INPUT) {
            // Replace the null pushed by the native input() call with the user's string
            if (!stack.isEmpty()) pop();
            push(value != null ? value : "");
            state = State.RUNNING;
        }
    }

    public PyVM(List<Instr> entryCode, Consumer<String> output, Map<String, Map<String, Object>> builtinModules) {
        this.output = output;
        if (builtinModules != null) {
            this.modules.putAll(builtinModules);
        }
        registerBuiltins();
        if (entryCode != null && !entryCode.isEmpty()) {
            frames.push(new Frame(entryCode, globals, true));
        } else {
            state = State.FINISHED;
        }
    }

    /**
     * Runs a new top-level code block in this VM's persistent globals (used by the REPL).
     */
    public void loadTopLevel(List<Instr> code) {
        frames.clear();
        tryHandlers.clear();
        stack.clear();
        errorMessage = null;
        sleepTicks = 0;
        state = State.RUNNING;
        frames.push(new Frame(code, globals, true));
    }

    public State getState() {
        return state;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void requestSleepTicks(int ticks) {
        this.sleepTicks = Math.max(1, ticks);
        this.state = State.SLEEPING;
    }

    public void stop() {
        this.state = State.FINISHED;
        frames.clear();
        stack.clear();
    }

    public State step(int maxOps) {
        if (state == State.FINISHED || state == State.ERROR || state == State.WAITING_INPUT) {
            return state;
        }
        if (state == State.SLEEPING) {
            if (--sleepTicks <= 0) {
                state = State.RUNNING;
            } else {
                return State.SLEEPING;
            }
        }

        int ops = 0;
        while (ops < maxOps && state == State.RUNNING && !frames.isEmpty()) {
            try {
                Frame frame = frames.peek();
                if (frame.ip >= frame.code.size()) {
                    frames.pop();
                    if (frames.isEmpty()) {
                        state = State.FINISHED;
                    }
                    continue;
                }
                Instr instr = frame.code.get(frame.ip++);
                execute(frame, instr);
                ops++;
            } catch (PyException e) {
                if (!handleException(e.getMessage())) {
                    state = State.ERROR;
                    errorMessage = e.getMessage();
                    output.accept("Error: " + errorMessage);
                }
            } catch (Exception e) {
                String msg = e.getClass().getSimpleName() + ": " + e.getMessage();
                if (!handleException(msg)) {
                    state = State.ERROR;
                    errorMessage = msg;
                    output.accept("RuntimeError: " + errorMessage);
                }
            }
        }
        if (frames.isEmpty() && state == State.RUNNING) {
            state = State.FINISHED;
        }
        return state;
    }

    private boolean handleException(String message) {
        if (tryHandlers.isEmpty()) return false;
        TryHandler h = tryHandlers.pop();
        while (frames.size() > h.frameDepth()) {
            frames.pop();
        }
        while (stack.size() > h.stackDepth()) {
            pop();
        }
        frames.peek().ip = h.catchIp();
        push(message);
        return true;
    }

    @SuppressWarnings("unchecked")
    private void execute(Frame frame, Instr instr) {
        switch (instr.op()) {
            case LOAD_CONST -> push(instr.arg());
            case LOAD_NAME -> {
                String name = (String) instr.arg();
                if (frame.locals.containsKey(name)) {
                    push(frame.locals.get(name));
                } else if (globals.containsKey(name)) {
                    push(globals.get(name));
                } else {
                    throw new PyException("NameError: name '" + name + "' is not defined (line " + instr.line() + ")");
                }
            }
            case STORE_NAME -> frame.locals.put((String) instr.arg(), pop());
            case DEL_NAME -> {
                String name = (String) instr.arg();
                if (!frame.locals.containsKey(name)) globals.remove(name);
                else frame.locals.remove(name);
            }
            case DEL_INDEX -> {
                Object index = pop();
                Object target = pop();
                if (target instanceof Map<?, ?> m) m.remove(index);
                else if (target instanceof List<?> l && index instanceof Number n) {
                    int idx = n.intValue();
                    if (idx < 0) idx += l.size();
                    l.remove(idx);
                } else {
                    throw new PyException("TypeError: object does not support item deletion");
                }
            }
            case LOAD_SLICE -> {
                Object stepObj = pop();
                Object stopObj = pop();
                Object startObj = pop();
                Object target = pop();
                push(evalSlice(target, startObj, stopObj, stepObj));
            }
            case LOAD_ATTR -> {
                String attr = (String) instr.arg();
                Object target = pop();
                push(resolveAttr(target, attr, instr.line()));
            }
            case STORE_ATTR -> {
                String attr = (String) instr.arg();
                Object value = pop();
                Object target = pop();
                if (target instanceof PyInstance inst) {
                    inst.fields.put(attr, value);
                } else if (target instanceof PyClass cls) {
                    cls.attrs.put(attr, value);
                } else {
                    throw new PyException("AttributeError: cannot set attribute '" + attr + "' (line " + instr.line() + ")");
                }
            }
            case SETUP_TRY -> tryHandlers.push(new TryHandler(frames.size(), stack.size(), (Integer) instr.arg()));
            case POP_TRY -> {
                if (!tryHandlers.isEmpty()) tryHandlers.pop();
            }
            case RAISE -> {
                Object err = pop();
                throw new PyException(stringify(err));
            }
            case MAKE_CLASS -> {
                PyBytecode.ClassDef def = (PyBytecode.ClassDef) instr.arg();
                Map<String, Object> classAttrs = new LinkedHashMap<>();
                PyVM bodyVm = new PyVM(def.bodyCode(), output, modules);
                bodyVm.globals.putAll(this.globals);
                // Execute class body synchronously into classAttrs
                Frame classFrame = new Frame(def.bodyCode(), classAttrs, false);
                bodyVm.frames.clear();
                bodyVm.frames.push(classFrame);
                bodyVm.state = State.RUNNING;
                bodyVm.step(5000);
                push(new PyClass(def.name(), classAttrs));
            }
            case LOAD_INDEX -> {
                Object index = pop();
                Object target = pop();
                push(getIndex(target, index, instr.line()));
            }
            case STORE_INDEX -> {
                Object value = pop();
                Object index = pop();
                Object target = pop();
                setIndex(target, index, value, instr.line());
            }
            case BUILD_LIST -> {
                int n = (Integer) instr.arg();
                List<Object> list = new ArrayList<>(n);
                for (int i = 0; i < n; i++) list.add(pop());
                Collections.reverse(list);
                push(list);
            }
            case BUILD_DICT -> {
                int pairs = (Integer) instr.arg();
                List<Object> entries = new ArrayList<>(pairs * 2);
                for (int i = 0; i < pairs * 2; i++) entries.add(pop());
                Collections.reverse(entries);
                Map<Object, Object> map = new LinkedHashMap<>();
                for (int i = 0; i < entries.size(); i += 2) {
                    map.put(entries.get(i), entries.get(i + 1));
                }
                push(map);
            }
            case BINARY_OP -> {
                Object b = pop();
                Object a = pop();
                push(evalBinary((String) instr.arg(), a, b, instr.line()));
            }
            case UNARY_OP -> {
                Object a = pop();
                String op = (String) instr.arg();
                if ("not".equals(op)) {
                    push(!isTruthy(a));
                } else if ("-".equals(op)) {
                    if (a instanceof Long l) push(-l);
                    else if (a instanceof Double d) push(-d);
                    else throw new PyException("TypeError: bad operand for unary '-'");
                }
            }
            case POP -> pop();
            case PRINT_EXPR -> {
                Object val = pop();
                if (val != null) {
                    output.accept(repr(val));
                }
            }
            case JUMP -> frame.ip = (Integer) instr.arg();
            case JUMP_IF_FALSE -> {
                if (!isTruthy(pop())) {
                    frame.ip = (Integer) instr.arg();
                }
            }
            case JUMP_IF_TRUE_OR_POP -> {
                if (isTruthy(peek())) {
                    frame.ip = (Integer) instr.arg();
                } else {
                    pop();
                }
            }
            case JUMP_IF_FALSE_OR_POP -> {
                if (!isTruthy(peek())) {
                    frame.ip = (Integer) instr.arg();
                } else {
                    pop();
                }
            }
            case GET_ITER -> {
                Object iterable = pop();
                if (iterable instanceof Iterable<?> it) {
                    push(it.iterator());
                } else if (iterable instanceof String s) {
                    List<Object> chars = new ArrayList<>(s.length());
                    for (int i = 0; i < s.length(); i++) chars.add(String.valueOf(s.charAt(i)));
                    push(chars.iterator());
                } else {
                    throw new PyException("TypeError: object is not iterable (line " + instr.line() + ")");
                }
            }
            case FOR_ITER -> {
                Iterator<?> it = (Iterator<?>) peek();
                if (it.hasNext()) {
                    push(it.next());
                } else {
                    pop();
                    frame.ip = (Integer) instr.arg();
                }
            }
            case MAKE_FUNC -> {
                FunctionDef def = (FunctionDef) instr.arg();
                List<Object> defaults = new ArrayList<>(def.defaultCount());
                for (int i = 0; i < def.defaultCount(); i++) defaults.add(pop());
                Collections.reverse(defaults);
                push(new PyFunction(def, defaults));
            }
            case CALL -> {
                PyBytecode.CallSpec spec = (PyBytecode.CallSpec) instr.arg();
                Map<String, Object> kwargs = new LinkedHashMap<>();
                List<Object> kwVals = new ArrayList<>(spec.kwNames().size());
                for (int i = 0; i < spec.kwNames().size(); i++) kwVals.add(pop());
                Collections.reverse(kwVals);
                for (int i = 0; i < spec.kwNames().size(); i++) {
                    kwargs.put(spec.kwNames().get(i), kwVals.get(i));
                }
                List<Object> args = new ArrayList<>(spec.posCount());
                for (int i = 0; i < spec.posCount(); i++) args.add(pop());
                Collections.reverse(args);
                Object callee = pop();

                if (callee instanceof PyNativeFunc nativeFunc) {
                    Object res = nativeFunc.call(this, args);
                    push(res);
                } else if (callee instanceof PyFunction fn) {
                    callPyFunction(fn, args, kwargs);
                } else if (callee instanceof BoundMethod bm) {
                    List<Object> boundArgs = new ArrayList<>(args.size() + 1);
                    boundArgs.add(bm.self());
                    boundArgs.addAll(args);
                    callPyFunction(bm.fn(), boundArgs, kwargs);
                } else if (callee instanceof PyClass cls) {
                    PyInstance inst = new PyInstance(cls);
                    Object init = cls.attrs.get("__init__");
                    if (init instanceof PyFunction initFn) {
                        List<Object> initArgs = new ArrayList<>(args.size() + 1);
                        initArgs.add(inst);
                        initArgs.addAll(args);
                        PyVM initVm = new PyVM(List.of(), output, modules);
                        initVm.setModuleLoader(this.moduleLoader);
                        initVm.globals.putAll(this.globals);
                        initVm.callPyFunction(initFn, initArgs, kwargs);
                        initVm.state = State.RUNNING;
                        initVm.step(5000);
                        if (initVm.state == State.ERROR) {
                            throw new PyException(initVm.errorMessage);
                        }
                    }
                    push(inst);
                } else {
                    throw new PyException("TypeError: object is not callable (line " + instr.line() + ")");
                }
            }
            case RETURN -> {
                Object retVal = pop();
                frames.pop();
                if (frames.isEmpty()) {
                    state = State.FINISHED;
                } else {
                    push(retVal);
                }
            }
            case IMPORT -> {
                String modName = (String) instr.arg();
                Map<String, Object> mod = modules.get(modName);
                if (mod == null && moduleLoader != null) {
                    String src = moduleLoader.apply(modName);
                    if (src != null) {
                        List<Instr> modCode = PyCompiler.compile(src);
                        PyVM modVm = new PyVM(modCode, output, modules);
                        modVm.setModuleLoader(this.moduleLoader);
                        modVm.step(10_000);
                        if (modVm.state == State.ERROR) {
                            throw new PyException("ImportError in '" + modName + "': " + modVm.errorMessage);
                        }
                        mod = new LinkedHashMap<>(modVm.globals);
                        modules.put(modName, mod);
                    }
                }
                if (mod == null) {
                    throw new PyException("ImportError: no module named '" + modName + "'");
                }
                push(mod);
            }
        }
    }

    private void callPyFunction(PyFunction pyFn, List<Object> args, Map<String, Object> kwargs) {
        FunctionDef fn = pyFn.def();
        if (frames.size() >= 64) {
            throw new PyException("RecursionError: maximum recursion depth exceeded");
        }
        int totalParams = fn.params().size();
        int firstDefaultIdx = totalParams - pyFn.defaults().size();
        Map<String, Object> fnLocals = new HashMap<>();

        for (int i = 0; i < args.size() && i < totalParams; i++) {
            fnLocals.put(fn.params().get(i), args.get(i));
        }
        if (kwargs != null) {
            fnLocals.putAll(kwargs);
        }
        for (int i = 0; i < totalParams; i++) {
            String param = fn.params().get(i);
            if (!fnLocals.containsKey(param)) {
                if (i >= firstDefaultIdx) {
                    fnLocals.put(param, pyFn.defaults().get(i - firstDefaultIdx));
                } else {
                    throw new PyException("TypeError: " + fn.name() + "() missing required argument '" + param + "'");
                }
            }
        }
        frames.push(new Frame(fn.code(), fnLocals, false));
    }

    private Object evalSlice(Object target, Object startObj, Object stopObj, Object stepObj) {
        int step = stepObj == null ? 1 : (int) toLong(stepObj);
        if (step == 0) throw new PyException("ValueError: slice step cannot be zero");
        int len;
        if (target instanceof String s) len = s.length();
        else if (target instanceof List<?> l) len = l.size();
        else throw new PyException("TypeError: object is not sliceable");

        int start = startObj == null ? (step > 0 ? 0 : len - 1) : (int) toLong(startObj);
        int stop = stopObj == null ? (step > 0 ? len : -1) : (int) toLong(stopObj);
        if (start < 0) start += len;
        if (stop < 0 && stopObj != null) stop += len;
        start = Math.max(0, Math.min(len, start));
        stop = Math.max(-1, Math.min(len, stop));

        if (target instanceof String s) {
            StringBuilder sb = new StringBuilder();
            if (step > 0) {
                for (int i = start; i < stop; i += step) sb.append(s.charAt(i));
            } else {
                for (int i = Math.min(len - 1, start); i > stop; i += step) sb.append(s.charAt(i));
            }
            return sb.toString();
        } else {
            List<?> l = (List<?>) target;
            List<Object> out = new ArrayList<>();
            if (step > 0) {
                for (int i = start; i < stop; i += step) out.add(l.get(i));
            } else {
                for (int i = Math.min(len - 1, start); i > stop; i += step) out.add(l.get(i));
            }
            return out;
        }
    }

    @SuppressWarnings("unchecked")
    private Object resolveAttr(Object target, String attr, int line) {
        if (target instanceof PyInstance inst) {
            if (inst.fields.containsKey(attr)) return inst.fields.get(attr);
            if (inst.cls.attrs.containsKey(attr)) {
                Object member = inst.cls.attrs.get(attr);
                if (member instanceof PyFunction fn) return new BoundMethod(inst, fn);
                return member;
            }
            throw new PyException("AttributeError: '" + inst.cls.name + "' object has no attribute '" + attr + "'");
        }
        if (target instanceof PyClass cls) {
            if (cls.attrs.containsKey(attr)) return cls.attrs.get(attr);
            throw new PyException("AttributeError: class '" + cls.name + "' has no attribute '" + attr + "'");
        }
        if (target instanceof Map<?, ?> rawMap) {
            if (rawMap.containsKey(attr)) return rawMap.get(attr);
            Map<Object, Object> map = (Map<Object, Object>) rawMap;
            return switch (attr) {
                case "keys" -> (PyNativeFunc) (vm, args) -> new ArrayList<>(map.keySet());
                case "values" -> (PyNativeFunc) (vm, args) -> new ArrayList<>(map.values());
                case "items" -> (PyNativeFunc) (vm, args) -> {
                    List<Object> out = new ArrayList<>();
                    for (var e : map.entrySet()) out.add(new ArrayList<>(List.of(e.getKey(), e.getValue())));
                    return out;
                };
                case "get" -> (PyNativeFunc) (vm, args) -> {
                    Object def = args.size() > 1 ? args.get(1) : null;
                    return map.containsKey(args.get(0)) ? map.get(args.get(0)) : def;
                };
                case "pop" -> (PyNativeFunc) (vm, args) -> map.remove(args.get(0));
                case "copy" -> (PyNativeFunc) (vm, args) -> new LinkedHashMap<>(map);
                case "clear" -> (PyNativeFunc) (vm, args) -> { map.clear(); return null; };
                default -> throw new PyException("AttributeError: module/dict has no attribute '" + attr + "' (line " + line + ")");
            };
        }
        if (target instanceof List<?> rawList) {
            List<Object> list = (List<Object>) rawList;
            return switch (attr) {
                case "append" -> (PyNativeFunc) (vm, args) -> {
                    if (list.size() >= MAX_COLLECTION_SIZE) throw new PyException("MemoryError: list size limit exceeded");
                    list.add(args.get(0));
                    return null;
                };
                case "extend" -> (PyNativeFunc) (vm, args) -> {
                    if (args.get(0) instanceof Iterable<?> it) {
                        for (Object o : it) {
                            if (list.size() >= MAX_COLLECTION_SIZE) throw new PyException("MemoryError: list size limit exceeded");
                            list.add(o);
                        }
                    }
                    return null;
                };
                case "pop" -> (PyNativeFunc) (vm, args) -> {
                    int idx = args.isEmpty() ? list.size() - 1 : (int) toLong(args.get(0));
                    if (idx < 0) idx += list.size();
                    return list.remove(idx);
                };
                case "reverse" -> (PyNativeFunc) (vm, args) -> { Collections.reverse(list); return null; };
                case "sort" -> (PyNativeFunc) (vm, args) -> { list.sort(PyVM::compare); return null; };
                case "count" -> (PyNativeFunc) (vm, args) -> {
                    long c = 0;
                    for (Object x : list) if (Objects.equals(x, args.get(0))) c++;
                    return c;
                };
                case "index" -> (PyNativeFunc) (vm, args) -> (long) list.indexOf(args.get(0));
                case "copy" -> (PyNativeFunc) (vm, args) -> new ArrayList<>(list);
                case "clear" -> (PyNativeFunc) (vm, args) -> { list.clear(); return null; };
                default -> throw new PyException("AttributeError: list has no attribute '" + attr + "'");
            };
        }
        if (target instanceof String s) {
            return switch (attr) {
                case "upper" -> (PyNativeFunc) (vm, args) -> s.toUpperCase();
                case "lower" -> (PyNativeFunc) (vm, args) -> s.toLowerCase();
                case "strip" -> (PyNativeFunc) (vm, args) -> s.trim();
                case "startswith" -> (PyNativeFunc) (vm, args) -> s.startsWith(stringify(args.get(0)));
                case "endswith" -> (PyNativeFunc) (vm, args) -> s.endsWith(stringify(args.get(0)));
                case "find" -> (PyNativeFunc) (vm, args) -> (long) s.indexOf(stringify(args.get(0)));
                case "replace" -> (PyNativeFunc) (vm, args) -> s.replace(stringify(args.get(0)), stringify(args.get(1)));
                case "join" -> (PyNativeFunc) (vm, args) -> {
                    StringBuilder sb = new StringBuilder();
                    boolean first = true;
                    if (args.get(0) instanceof Iterable<?> it) {
                        for (Object o : it) {
                            if (!first) sb.append(s);
                            sb.append(stringify(o));
                            first = false;
                        }
                    }
                    return sb.toString();
                };
                case "split" -> (PyNativeFunc) (vm, args) -> {
                    String sep = args.isEmpty() ? "\\s+" : java.util.regex.Pattern.quote(stringify(args.get(0)));
                    List<Object> out = new ArrayList<>();
                    for (String p : s.split(sep)) out.add(p);
                    return out;
                };
                default -> throw new PyException("AttributeError: str has no attribute '" + attr + "'");
            };
        }
        throw new PyException("AttributeError: cannot access '" + attr + "' (line " + line + ")");
    }

    private Object getIndex(Object target, Object index, int line) {
        if (target instanceof List<?> list && index instanceof Number n) {
            int i = n.intValue();
            if (i < 0) i += list.size();
            return list.get(i);
        }
        if (target instanceof Map<?, ?> map) {
            return map.get(index);
        }
        if (target instanceof String s && index instanceof Number n) {
            int i = n.intValue();
            if (i < 0) i += s.length();
            return String.valueOf(s.charAt(i));
        }
        throw new PyException("TypeError: object is not subscriptable (line " + line + ")");
    }

    @SuppressWarnings("unchecked")
    private void setIndex(Object target, Object index, Object value, int line) {
        if (target instanceof List<?> raw && index instanceof Number n) {
            List<Object> list = (List<Object>) raw;
            int i = n.intValue();
            if (i < 0) i += list.size();
            list.set(i, value);
            return;
        }
        if (target instanceof Map<?, ?> raw) {
            ((Map<Object, Object>) raw).put(index, value);
            return;
        }
        throw new PyException("TypeError: object does not support item assignment (line " + line + ")");
    }

    private Object evalBinary(String op, Object a, Object b, int line) {
        return switch (op) {
            case "+" -> {
                if (a instanceof String || b instanceof String) {
                    String sa = stringify(a);
                    String sb = stringify(b);
                    if (sa.length() + sb.length() > MAX_STRING_LEN) throw new PyException("MemoryError: string length limit exceeded");
                    yield sa + sb;
                }
                if (a instanceof Long la && b instanceof Long lb) yield Long.valueOf(la + lb);
                yield Double.valueOf(toDouble(a) + toDouble(b));
            }
            case "-" -> {
                if (a instanceof Long la && b instanceof Long lb) yield Long.valueOf(la - lb);
                yield Double.valueOf(toDouble(a) - toDouble(b));
            }
            case "*" -> {
                if (a instanceof String s && b instanceof Number n) {
                    long count = Math.max(0L, n.longValue());
                    if ((long) s.length() * count > MAX_STRING_LEN) throw new PyException("MemoryError: string length limit exceeded");
                    yield s.repeat((int) count);
                }
                if (a instanceof Long la && b instanceof Long lb) yield Long.valueOf(la * lb);
                yield Double.valueOf(toDouble(a) * toDouble(b));
            }
            case "/" -> Double.valueOf(toDouble(a) / toDouble(b));
            case "//" -> Long.valueOf(Math.floorDiv(toLong(a), toLong(b)));
            case "**" -> {
                if (a instanceof Long la && b instanceof Long lb && lb >= 0) {
                    yield Long.valueOf((long) Math.pow(la, lb));
                }
                yield Double.valueOf(Math.pow(toDouble(a), toDouble(b)));
            }
            case "%" -> {
                if (a instanceof Long la && b instanceof Long lb) yield Long.valueOf(Math.floorMod(la, lb));
                yield Double.valueOf(toDouble(a) % toDouble(b));
            }
            case "==" -> Objects.equals(a, b);
            case "!=" -> !Objects.equals(a, b);
            case "<" -> compare(a, b) < 0;
            case "<=" -> compare(a, b) <= 0;
            case ">" -> compare(a, b) > 0;
            case ">=" -> compare(a, b) >= 0;
            case "in" -> {
                if (b instanceof List<?> l) yield l.contains(a);
                if (b instanceof Map<?, ?> m) yield m.containsKey(a);
                if (b instanceof String s) yield s.contains(stringify(a));
                throw new PyException("TypeError: argument of type is not iterable (line " + line + ")");
            }
            default -> throw new PyException("Unsupported operator '" + op + "' (line " + line + ")");
        };
    }

    private void registerBuiltins() {
        globals.put("print", (PyNativeFunc) (vm, args) -> {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < args.size(); i++) {
                if (i > 0) sb.append(' ');
                sb.append(stringify(args.get(i)));
            }
            output.accept(sb.toString());
            return null;
        });
        globals.put("len", (PyNativeFunc) (vm, args) -> {
            Object x = args.get(0);
            if (x instanceof String s) return (long) s.length();
            if (x instanceof List<?> l) return (long) l.size();
            if (x instanceof Map<?, ?> m) return (long) m.size();
            throw new PyException("TypeError: object has no len()");
        });
        globals.put("range", (PyNativeFunc) (vm, args) -> {
            long start = 0, stop, step = 1;
            if (args.size() == 1) {
                stop = toLong(args.get(0));
            } else if (args.size() == 2) {
                start = toLong(args.get(0));
                stop = toLong(args.get(1));
            } else {
                start = toLong(args.get(0));
                stop = toLong(args.get(1));
                step = toLong(args.get(2));
            }
            if (step == 0) throw new PyException("ValueError: range() arg 3 must not be zero");
            List<Object> list = new ArrayList<>();
            if (step > 0) {
                for (long i = start; i < stop && list.size() < 10_000; i += step) list.add(i);
            } else {
                for (long i = start; i > stop && list.size() < 10_000; i += step) list.add(i);
            }
            return list;
        });
        globals.put("str", (PyNativeFunc) (vm, args) -> args.isEmpty() ? "" : stringify(args.get(0)));
        globals.put("int", (PyNativeFunc) (vm, args) -> toLong(args.get(0)));
        globals.put("float", (PyNativeFunc) (vm, args) -> toDouble(args.get(0)));
        globals.put("bool", (PyNativeFunc) (vm, args) -> isTruthy(args.get(0)));
        globals.put("abs", (PyNativeFunc) (vm, args) -> {
            Object a = args.get(0);
            if (a instanceof Long l) return Long.valueOf(Math.abs(l));
            return Double.valueOf(Math.abs(toDouble(a)));
        });
        globals.put("dir", (PyNativeFunc) (vm, args) -> {
            List<Object> names = new ArrayList<>();
            if (args.isEmpty()) {
                globals.keySet().stream().sorted().forEach(names::add);
            } else {
                Object obj = args.get(0);
                if (obj instanceof Map<?, ?> m) {
                    m.keySet().stream().map(PyVM::stringify).sorted().forEach(names::add);
                } else if (obj instanceof PyInstance inst) {
                    java.util.Set<String> all = new java.util.TreeSet<>();
                    all.addAll(inst.fields.keySet());
                    all.addAll(inst.cls.attrs.keySet());
                    names.addAll(all);
                } else if (obj instanceof PyClass cls) {
                    cls.attrs.keySet().stream().sorted().forEach(names::add);
                } else if (obj instanceof List<?>) {
                    names.addAll(List.of("append", "clear", "count", "extend", "index", "pop", "reverse", "sort"));
                } else if (obj instanceof String) {
                    names.addAll(List.of("endswith", "find", "join", "lower", "replace", "split", "startswith", "strip", "upper"));
                }
            }
            return names;
        });
        globals.put("help", (PyNativeFunc) (vm, args) -> {
            if (args.isEmpty()) {
                output.accept("PyCraft MicroPython — Modules: " + String.join(", ", modules.keySet().stream().sorted().toList()));
                output.accept("Try: dir(), dir(math), import math, help(math)");
            } else if (args.get(0) instanceof Map<?, ?> m) {
                output.accept("Members: " + String.join(", ", m.keySet().stream().map(PyVM::stringify).sorted().toList()));
            } else {
                output.accept("Type: " + typeName(args.get(0)));
            }
            return null;
        });
        globals.put("type", (PyNativeFunc) (vm, args) -> {
            Object o = args.get(0);
            if (o instanceof Long) return globals.get("int");
            if (o instanceof Double) return globals.get("float");
            if (o instanceof String) return globals.get("str");
            if (o instanceof Boolean) return globals.get("bool");
            if (o instanceof List<?>) return globals.get("list");
            if (o instanceof Map<?, ?>) return globals.get("dict");
            if (o instanceof PyInstance inst) return inst.cls;
            return "<class '" + typeName(o) + "'>";
        });
        globals.put("globals", (PyNativeFunc) (vm, args) -> this.globals);
        globals.put("min", (PyNativeFunc) (vm, args) -> {
            List<?> items = (args.size() == 1 && args.get(0) instanceof List<?> l) ? l : args;
            Object best = items.get(0);
            for (Object o : items) if (compare(o, best) < 0) best = o;
            return best;
        });
        globals.put("max", (PyNativeFunc) (vm, args) -> {
            List<?> items = (args.size() == 1 && args.get(0) instanceof List<?> l) ? l : args;
            Object best = items.get(0);
            for (Object o : items) if (compare(o, best) > 0) best = o;
            return best;
        });
        globals.put("sum", (PyNativeFunc) (vm, args) -> {
            double total = 0;
            boolean allLong = true;
            long lTotal = 0;
            if (args.get(0) instanceof Iterable<?> it) {
                for (Object o : it) {
                    if (o instanceof Long l) { lTotal += l; total += l; }
                    else { allLong = false; total += toDouble(o); }
                }
            }
            if (allLong) return Long.valueOf(lTotal);
            return Double.valueOf(total);
        });
        globals.put("round", (PyNativeFunc) (vm, args) -> {
            double v = toDouble(args.get(0));
            if (args.size() == 1) return Long.valueOf(Math.round(v));
            double scale = Math.pow(10, toLong(args.get(1)));
            return Double.valueOf(Math.round(v * scale) / scale);
        });
        globals.put("pow", (PyNativeFunc) (vm, args) -> Double.valueOf(Math.pow(toDouble(args.get(0)), toDouble(args.get(1)))));
        globals.put("chr", (PyNativeFunc) (vm, args) -> String.valueOf((char) toLong(args.get(0))));
        globals.put("ord", (PyNativeFunc) (vm, args) -> (long) stringify(args.get(0)).charAt(0));
        globals.put("hex", (PyNativeFunc) (vm, args) -> "0x" + Long.toHexString(toLong(args.get(0))));
        globals.put("bin", (PyNativeFunc) (vm, args) -> "0b" + Long.toBinaryString(toLong(args.get(0))));
        globals.put("oct", (PyNativeFunc) (vm, args) -> "0o" + Long.toOctalString(toLong(args.get(0))));
        globals.put("sorted", (PyNativeFunc) (vm, args) -> {
            List<Object> copy = new ArrayList<>();
            if (args.get(0) instanceof Iterable<?> it) it.forEach(copy::add);
            copy.sort(PyVM::compare);
            return copy;
        });
        globals.put("reversed", (PyNativeFunc) (vm, args) -> {
            List<Object> copy = new ArrayList<>();
            if (args.get(0) instanceof Iterable<?> it) it.forEach(copy::add);
            Collections.reverse(copy);
            return copy;
        });
        globals.put("enumerate", (PyNativeFunc) (vm, args) -> {
            List<Object> out = new ArrayList<>();
            long idx = args.size() > 1 ? toLong(args.get(1)) : 0;
            if (args.get(0) instanceof Iterable<?> it) {
                for (Object o : it) out.add(new ArrayList<>(List.of(idx++, o)));
            }
            return out;
        });
        globals.put("any", (PyNativeFunc) (vm, args) -> {
            if (args.get(0) instanceof Iterable<?> it) {
                for (Object o : it) if (isTruthy(o)) return Boolean.TRUE;
            }
            return Boolean.FALSE;
        });
        globals.put("all", (PyNativeFunc) (vm, args) -> {
            if (args.get(0) instanceof Iterable<?> it) {
                for (Object o : it) if (!isTruthy(o)) return Boolean.FALSE;
            }
            return Boolean.TRUE;
        });
        globals.put("list", (PyNativeFunc) (vm, args) -> {
            List<Object> out = new ArrayList<>();
            if (!args.isEmpty() && args.get(0) instanceof Iterable<?> it) it.forEach(out::add);
            else if (!args.isEmpty() && args.get(0) instanceof String s) {
                for (int i = 0; i < s.length(); i++) out.add(String.valueOf(s.charAt(i)));
            }
            return out;
        });
        globals.put("dict", (PyNativeFunc) (vm, args) -> new LinkedHashMap<>());
        globals.put("input", (PyNativeFunc) (vm, args) -> {
            if (!args.isEmpty()) {
                output.accept(stringify(args.get(0)));
            }
            state = State.WAITING_INPUT;
            return null;
        });
        globals.put("eval", (PyNativeFunc) (vm, args) -> {
            String exprSrc = stringify(args.get(0));
            List<Instr> exprCode = PyCompiler.compile("__eval_res = (" + exprSrc + ")");
            PyVM sub = new PyVM(exprCode, output, modules);
            sub.globals.putAll(this.globals);
            sub.step(5000);
            if (sub.state == State.ERROR) throw new PyException(sub.errorMessage);
            return sub.globals.get("__eval_res");
        });
        globals.put("exec", (PyNativeFunc) (vm, args) -> {
            String codeSrc = stringify(args.get(0));
            List<Instr> execCode = PyCompiler.compile(codeSrc);
            PyVM sub = new PyVM(execCode, output, modules);
            sub.globals.putAll(this.globals);
            sub.step(5000);
            if (sub.state == State.ERROR) throw new PyException(sub.errorMessage);
            this.globals.putAll(sub.globals);
            return null;
        });
    }

    public static String typeName(Object o) {
        if (o == null) return "NoneType";
        if (o instanceof Boolean) return "bool";
        if (o instanceof Long) return "int";
        if (o instanceof Double) return "float";
        if (o instanceof String) return "str";
        if (o instanceof List<?>) return "list";
        if (o instanceof Map<?, ?>) return "dict";
        if (o instanceof FunctionDef || o instanceof PyNativeFunc) return "function";
        return o.getClass().getSimpleName();
    }

    public static String repr(Object o) {
        if (o instanceof String s) return "'" + s + "'";
        return stringify(o);
    }

    public static boolean isTruthy(Object o) {
        if (o == null) return false;
        if (o instanceof Boolean b) return b;
        if (o instanceof Long l) return l != 0L;
        if (o instanceof Double d) return d != 0.0;
        if (o instanceof String s) return !s.isEmpty();
        if (o instanceof List<?> l) return !l.isEmpty();
        if (o instanceof Map<?, ?> m) return !m.isEmpty();
        return true;
    }

    public static String stringify(Object o) {
        if (o == null) return "None";
        if (o instanceof Boolean b) return b ? "True" : "False";
        return String.valueOf(o);
    }

    public static long toLong(Object o) {
        if (o instanceof Long l) return l;
        if (o instanceof Double d) return d.longValue();
        if (o instanceof Boolean b) return b ? 1L : 0L;
        if (o instanceof String s) return Long.parseLong(s.trim());
        throw new PyException("TypeError: cannot convert to int");
    }

    public static double toDouble(Object o) {
        if (o instanceof Double d) return d;
        if (o instanceof Long l) return l.doubleValue();
        if (o instanceof Boolean b) return b ? 1.0 : 0.0;
        if (o instanceof String s) return Double.parseDouble(s.trim());
        throw new PyException("TypeError: cannot convert to float");
    }

    private static int compare(Object a, Object b) {
        if (a instanceof Number && b instanceof Number) {
            return Double.compare(toDouble(a), toDouble(b));
        }
        if (a instanceof String sa && b instanceof String sb) {
            return sa.compareTo(sb);
        }
        throw new PyException("TypeError: unorderable types");
    }
}
