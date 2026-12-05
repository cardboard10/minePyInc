package com.pycraft.vm;

import com.pycraft.vm.PyBytecode.FunctionDef;
import com.pycraft.vm.PyBytecode.Instr;
import com.pycraft.vm.PyBytecode.Op;
import com.pycraft.vm.PyLexer.Token;
import com.pycraft.vm.PyLexer.Type;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Single-pass recursive-descent MicroPython compiler emitting stack-based bytecode.
 */
public final class PyCompiler {

    private final List<Token> tokens;
    private final boolean replMode;
    private int pos = 0;

    private List<Instr> code = new ArrayList<>();
    private final Deque<LoopContext> loops = new ArrayDeque<>();

    private static final class LoopContext {
        final int startIp;
        final List<Integer> breakJumps = new ArrayList<>();

        LoopContext(int startIp) {
            this.startIp = startIp;
        }
    }

    private PyCompiler(List<Token> tokens, boolean replMode) {
        this.tokens = tokens;
        this.replMode = replMode;
    }

    public static List<Instr> compile(String source) {
        List<Token> tokens = PyLexer.tokenize(source);
        PyCompiler compiler = new PyCompiler(tokens, false);
        compiler.parseModule();
        return compiler.code;
    }

    public static List<Instr> compileRepl(String source) {
        List<Token> tokens = PyLexer.tokenize(source);
        PyCompiler compiler = new PyCompiler(tokens, true);
        compiler.parseModule();
        return compiler.code;
    }

    private void parseModule() {
        while (!check(Type.EOF)) {
            if (match(Type.NEWLINE)) continue;
            parseStmt();
        }
        emit(Op.LOAD_CONST, null);
        emit(Op.RETURN, null);
    }

    private void parseStmt() {
        if (match(Type.IF)) {
            parseIf();
        } else if (match(Type.WHILE)) {
            parseWhile();
        } else if (match(Type.FOR)) {
            parseFor();
        } else if (match(Type.DEF)) {
            parseDef();
        } else if (match(Type.CLASS)) {
            parseClass();
        } else if (match(Type.TRY)) {
            parseTry();
        } else if (match(Type.RAISE)) {
            if (!check(Type.NEWLINE) && !check(Type.EOF)) {
                parseExpr();
            } else {
                emit(Op.LOAD_CONST, "Exception");
            }
            emit(Op.RAISE, null);
            consumeNewlineOrEof();
        } else if (match(Type.RETURN)) {
            if (!check(Type.NEWLINE) && !check(Type.EOF)) {
                parseExpr();
            } else {
                emit(Op.LOAD_CONST, null);
            }
            emit(Op.RETURN, null);
            consumeNewlineOrEof();
        } else if (match(Type.BREAK)) {
            if (loops.isEmpty()) throw error("'break' outside loop");
            int jumpIdx = emit(Op.JUMP, -1);
            loops.peek().breakJumps.add(jumpIdx);
            consumeNewlineOrEof();
        } else if (match(Type.CONTINUE)) {
            if (loops.isEmpty()) throw error("'continue' outside loop");
            emit(Op.JUMP, loops.peek().startIp);
            consumeNewlineOrEof();
        } else if (match(Type.PASS)) {
            consumeNewlineOrEof();
        } else if (match(Type.DEL)) {
            Token target = consume(Type.IDENT, "Expected target after 'del'");
            if (match(Type.LBRACKET)) {
                emit(Op.LOAD_NAME, target.text());
                parseExpr();
                consume(Type.RBRACKET, "Expected ']' in del statement");
                emit(Op.DEL_INDEX, null);
            } else {
                emit(Op.DEL_NAME, target.text());
            }
            consumeNewlineOrEof();
        } else if (match(Type.IMPORT)) {
            do {
                Token mod = consume(Type.IDENT, "Expected module name after 'import'");
                String bindName = mod.text();
                if (match(Type.AS)) {
                    bindName = consume(Type.IDENT, "Expected alias after 'as'").text();
                }
                emit(Op.IMPORT, mod.text());
                emit(Op.STORE_NAME, bindName);
            } while (match(Type.COMMA));
            consumeNewlineOrEof();
        } else if (match(Type.FROM)) {
            Token mod = consume(Type.IDENT, "Expected module name after 'from'");
            consume(Type.IMPORT, "Expected 'import' after module name");
            do {
                Token sym = consume(Type.IDENT, "Expected symbol name");
                String bindName = sym.text();
                if (match(Type.AS)) {
                    bindName = consume(Type.IDENT, "Expected alias after 'as'").text();
                }
                emit(Op.IMPORT, mod.text());
                emit(Op.LOAD_ATTR, sym.text());
                emit(Op.STORE_NAME, bindName);
            } while (match(Type.COMMA));
            consumeNewlineOrEof();
        } else {
            parseSimpleStmt();
        }
    }

    private void parseSimpleStmt() {
        // Assignment: name = expr, name += expr, or target[idx] = expr
        if (check(Type.IDENT) && isAssignOp(peekNext().type())) {
            Token name = advance();
            Type op = advance().type();
            if (op == Type.EQ) {
                parseExpr();
                emit(Op.STORE_NAME, name.text());
            } else {
                emit(Op.LOAD_NAME, name.text());
                parseExpr();
                String binOp = switch (op) {
                    case PLUS_EQ -> "+";
                    case MINUS_EQ -> "-";
                    case STAR_EQ -> "*";
                    case SLASH_EQ -> "/";
                    default -> throw error("Unexpected assign op");
                };
                emit(Op.BINARY_OP, binOp);
                emit(Op.STORE_NAME, name.text());
            }
            consumeNewlineOrEof();
            return;
        }

        // Attribute assignment: obj.attr = expr
        if (check(Type.IDENT) && peekNext().type() == Type.DOT) {
            int save = pos;
            int saveCodeSize = code.size();
            Token obj = advance();
            advance(); // '.'
            if (check(Type.IDENT)) {
                Token attr = advance();
                if (match(Type.EQ)) {
                    emit(Op.LOAD_NAME, obj.text());
                    parseExpr();
                    emit(Op.STORE_ATTR, attr.text());
                    consumeNewlineOrEof();
                    return;
                }
            }
            pos = save;
            code.subList(saveCodeSize, code.size()).clear();
        }

        // Index assignment: name[idx] = expr
        if (check(Type.IDENT) && peekNext().type() == Type.LBRACKET) {
            int save = pos;
            Token name = advance();
            advance(); // '['
            int saveCodeSize = code.size();
            emit(Op.LOAD_NAME, name.text());
            parseExpr();
            if (match(Type.RBRACKET) && match(Type.EQ)) {
                parseExpr();
                emit(Op.STORE_INDEX, null);
                consumeNewlineOrEof();
                return;
            }
            // Backtrack — it's an expression statement like a[0].foo()
            pos = save;
            code.subList(saveCodeSize, code.size()).clear();
        }

        parseExpr();
        if (match(Type.EQ)) {
            Instr last = code.remove(code.size() - 1);
            if (last.op() == Op.LOAD_INDEX) {
                parseExpr();
                emit(Op.STORE_INDEX, null);
            } else if (last.op() == Op.LOAD_ATTR) {
                parseExpr();
                emit(Op.STORE_ATTR, last.arg());
            } else if (last.op() == Op.LOAD_NAME) {
                parseExpr();
                emit(Op.STORE_NAME, last.arg());
            } else {
                throw error("Invalid assignment target");
            }
            consumeNewlineOrEof();
            return;
        }
        emit(replMode ? Op.PRINT_EXPR : Op.POP, null);
        consumeNewlineOrEof();
    }

    private void parseIf() {
        List<Integer> endJumps = new ArrayList<>();
        parseExpr();
        consume(Type.COLON, "Expected ':' after if condition");
        int falseJump = emit(Op.JUMP_IF_FALSE, -1);
        parseSuite();
        endJumps.add(emit(Op.JUMP, -1));
        patch(falseJump, code.size());

        while (match(Type.ELIF)) {
            parseExpr();
            consume(Type.COLON, "Expected ':' after elif condition");
            int nextFalse = emit(Op.JUMP_IF_FALSE, -1);
            parseSuite();
            endJumps.add(emit(Op.JUMP, -1));
            patch(nextFalse, code.size());
        }

        if (match(Type.ELSE)) {
            consume(Type.COLON, "Expected ':' after else");
            parseSuite();
        }

        int endIp = code.size();
        for (int j : endJumps) {
            patch(j, endIp);
        }
    }

    private void parseWhile() {
        int loopStart = code.size();
        LoopContext ctx = new LoopContext(loopStart);
        loops.push(ctx);

        parseExpr();
        consume(Type.COLON, "Expected ':' after while condition");
        int exitJump = emit(Op.JUMP_IF_FALSE, -1);
        parseSuite();
        emit(Op.JUMP, loopStart);

        int afterLoop = code.size();
        patch(exitJump, afterLoop);
        for (int bj : ctx.breakJumps) {
            patch(bj, afterLoop);
        }
        loops.pop();
    }

    private void parseFor() {
        Token varName = consume(Type.IDENT, "Expected loop variable after 'for'");
        consume(Type.IN, "Expected 'in' in for loop");
        parseExpr();
        consume(Type.COLON, "Expected ':' after for iterable");

        emit(Op.GET_ITER, null);
        int loopStart = code.size();
        LoopContext ctx = new LoopContext(loopStart);
        loops.push(ctx);

        int exitJump = emit(Op.FOR_ITER, -1);
        emit(Op.STORE_NAME, varName.text());
        parseSuite();
        emit(Op.JUMP, loopStart);

        int afterLoop = code.size();
        patch(exitJump, afterLoop);
        for (int bj : ctx.breakJumps) {
            patch(bj, afterLoop);
        }
        loops.pop();
    }

    private void parseDef() {
        Token name = consume(Type.IDENT, "Expected function name after 'def'");
        consume(Type.LPAREN, "Expected '(' after function name");
        List<String> params = new ArrayList<>();
        int defaultCount = 0;
        if (!check(Type.RPAREN)) {
            do {
                params.add(consume(Type.IDENT, "Expected parameter name").text());
                if (match(Type.EQ)) {
                    parseExpr();
                    defaultCount++;
                }
            } while (match(Type.COMMA));
        }
        consume(Type.RPAREN, "Expected ')' after parameters");
        consume(Type.COLON, "Expected ':' after function signature");

        List<Instr> outerCode = this.code;
        this.code = new ArrayList<>();
        parseSuite();
        emit(Op.LOAD_CONST, null);
        emit(Op.RETURN, null);
        List<Instr> funcCode = this.code;
        this.code = outerCode;

        emit(Op.MAKE_FUNC, new FunctionDef(name.text(), params, defaultCount, funcCode));
        emit(Op.STORE_NAME, name.text());
    }

    private void parseClass() {
        Token name = consume(Type.IDENT, "Expected class name after 'class'");
        if (match(Type.LPAREN)) {
            // Optional base class syntax class Foo(object):
            while (!check(Type.RPAREN) && !check(Type.EOF)) advance();
            consume(Type.RPAREN, "Expected ')' after base class");
        }
        consume(Type.COLON, "Expected ':' after class header");

        List<Instr> outerCode = this.code;
        this.code = new ArrayList<>();
        parseSuite();
        emit(Op.LOAD_CONST, null);
        emit(Op.RETURN, null);
        List<Instr> bodyCode = this.code;
        this.code = outerCode;

        emit(Op.MAKE_CLASS, new PyBytecode.ClassDef(name.text(), bodyCode));
        emit(Op.STORE_NAME, name.text());
    }

    private void parseTry() {
        consume(Type.COLON, "Expected ':' after 'try'");
        int setupIdx = emit(Op.SETUP_TRY, -1);
        parseSuite();
        emit(Op.POP_TRY, null);
        int endJump = emit(Op.JUMP, -1);

        consume(Type.EXCEPT, "Expected 'except' after try block");
        String errVar = null;
        if (!check(Type.COLON)) {
            // Optional exception type name, e.g. `except Exception as e:` or `except ValueError:`
            if (check(Type.IDENT)) advance();
            if (match(Type.AS)) {
                errVar = consume(Type.IDENT, "Expected variable name after 'as'").text();
            }
        }
        consume(Type.COLON, "Expected ':' after except clause");

        patch(setupIdx, code.size());
        if (errVar != null) {
            emit(Op.STORE_NAME, errVar);
        } else {
            emit(Op.POP, null);
        }
        parseSuite();
        patch(endJump, code.size());
    }

    private void parseSuite() {
        if (match(Type.NEWLINE)) {
            consume(Type.INDENT, "Expected indented block");
            while (!check(Type.DEDENT) && !check(Type.EOF)) {
                if (match(Type.NEWLINE)) continue;
                parseStmt();
            }
            consume(Type.DEDENT, "Expected dedent");
        } else {
            // Single-line suite, e.g. `if x: print(x)`
            parseSimpleStmt();
        }
    }

    // --- Expressions (precedence climbing) ---

    private void parseExpr() {
        parseOr();
    }

    private void parseOr() {
        parseAnd();
        while (match(Type.OR)) {
            int jump = emit(Op.JUMP_IF_TRUE_OR_POP, -1);
            parseAnd();
            patch(jump, code.size());
        }
    }

    private void parseAnd() {
        parseNot();
        while (match(Type.AND)) {
            int jump = emit(Op.JUMP_IF_FALSE_OR_POP, -1);
            parseNot();
            patch(jump, code.size());
        }
    }

    private void parseNot() {
        if (match(Type.NOT)) {
            parseNot();
            emit(Op.UNARY_OP, "not");
        } else {
            parseComparison();
        }
    }

    private void parseComparison() {
        parseAdd();
        while (check(Type.EQ_EQ) || check(Type.NOT_EQ) || check(Type.LT) || check(Type.LT_EQ)
                || check(Type.GT) || check(Type.GT_EQ) || check(Type.IN)) {
            Token op = advance();
            parseAdd();
            emit(Op.BINARY_OP, op.text());
        }
    }

    private void parseAdd() {
        parseMul();
        while (check(Type.PLUS) || check(Type.MINUS)) {
            Token op = advance();
            parseMul();
            emit(Op.BINARY_OP, op.text());
        }
    }

    private void parseMul() {
        parseUnary();
        while (check(Type.STAR) || check(Type.SLASH) || check(Type.FLOOR_DIV) || check(Type.PERCENT)) {
            Token op = advance();
            parseUnary();
            emit(Op.BINARY_OP, op.text());
        }
    }

    private void parseUnary() {
        if (match(Type.MINUS)) {
            parseUnary();
            emit(Op.UNARY_OP, "-");
        } else {
            parsePower();
        }
    }

    private void parsePower() {
        parsePostfix();
        if (match(Type.STAR_STAR)) {
            parseUnary();
            emit(Op.BINARY_OP, "**");
        }
    }

    private void parsePostfix() {
        parsePrimary();
        while (true) {
            if (match(Type.LPAREN)) {
                int posCount = 0;
                List<String> kwNames = new ArrayList<>();
                if (!check(Type.RPAREN)) {
                    do {
                        if (check(Type.RPAREN)) break;
                        if (check(Type.IDENT) && peekNext().type() == Type.EQ) {
                            String kw = advance().text();
                            advance(); // '='
                            parseExpr();
                            kwNames.add(kw);
                        } else {
                            parseExpr();
                            posCount++;
                        }
                    } while (match(Type.COMMA));
                }
                consume(Type.RPAREN, "Expected ')' after arguments");
                emit(Op.CALL, new PyBytecode.CallSpec(posCount, kwNames));
            } else if (match(Type.DOT)) {
                Token attr = consume(Type.IDENT, "Expected attribute name after '.'");
                emit(Op.LOAD_ATTR, attr.text());
            } else if (match(Type.LBRACKET)) {
                // Support both indexing a[i] and slicing a[start:stop:step]
                if (check(Type.COLON)) {
                    emit(Op.LOAD_CONST, null); // start = None
                    parseSliceRest();
                } else {
                    parseExpr();
                    if (check(Type.COLON)) {
                        parseSliceRest();
                    } else {
                        consume(Type.RBRACKET, "Expected ']' after index");
                        emit(Op.LOAD_INDEX, null);
                    }
                }
            } else {
                break;
            }
        }
    }

    private void parseSliceRest() {
        consume(Type.COLON, "Expected ':'");
        if (check(Type.COLON) || check(Type.RBRACKET)) {
            emit(Op.LOAD_CONST, null); // stop = None
        } else {
            parseExpr();
        }
        if (match(Type.COLON)) {
            if (check(Type.RBRACKET)) {
                emit(Op.LOAD_CONST, null); // step = None
            } else {
                parseExpr();
            }
        } else {
            emit(Op.LOAD_CONST, null); // step = None
        }
        consume(Type.RBRACKET, "Expected ']' after slice");
        emit(Op.LOAD_SLICE, null);
    }

    private void parsePrimary() {
        if (match(Type.NUMBER)) {
            String raw = previous().text();
            Object val;
            if (raw.contains(".")) {
                val = Double.parseDouble(raw);
            } else {
                val = Long.parseLong(raw);
            }
            emit(Op.LOAD_CONST, val);
        } else if (match(Type.STRING)) {
            emit(Op.LOAD_CONST, previous().text());
        } else if (match(Type.FSTRING)) {
            compileFString(previous().text());
        } else if (match(Type.TRUE)) {
            emit(Op.LOAD_CONST, Boolean.TRUE);
        } else if (match(Type.FALSE)) {
            emit(Op.LOAD_CONST, Boolean.FALSE);
        } else if (match(Type.NONE)) {
            emit(Op.LOAD_CONST, null);
        } else if (match(Type.IDENT)) {
            emit(Op.LOAD_NAME, previous().text());
        } else if (match(Type.LPAREN)) {
            if (match(Type.RPAREN)) {
                emit(Op.BUILD_LIST, 0);
            } else {
                parseExpr();
                if (match(Type.COMMA)) {
                    int count = 1;
                    while (!check(Type.RPAREN) && !check(Type.EOF)) {
                        parseExpr();
                        count++;
                        if (!match(Type.COMMA)) break;
                    }
                    consume(Type.RPAREN, "Expected ')' after tuple");
                    emit(Op.BUILD_LIST, count);
                } else {
                    consume(Type.RPAREN, "Expected ')'");
                }
            }
        } else if (match(Type.LBRACKET)) {
            int count = 0;
            if (!check(Type.RBRACKET)) {
                do {
                    if (check(Type.RBRACKET)) break;
                    parseExpr();
                    count++;
                } while (match(Type.COMMA));
            }
            consume(Type.RBRACKET, "Expected ']'");
            emit(Op.BUILD_LIST, count);
        } else if (match(Type.LBRACE)) {
            int pairs = 0;
            if (!check(Type.RBRACE)) {
                do {
                    if (check(Type.RBRACE)) break;
                    parseExpr();
                    consume(Type.COLON, "Expected ':' in dict literal");
                    parseExpr();
                    pairs++;
                } while (match(Type.COMMA));
            }
            consume(Type.RBRACE, "Expected '}'");
            emit(Op.BUILD_DICT, pairs);
        } else {
            throw error("Unexpected token: " + peek().text());
        }
    }

    // --- Helpers ---

    private void compileFString(String raw) {
        int parts = 0;
        int i = 0;
        StringBuilder lit = new StringBuilder();
        while (i < raw.length()) {
            char c = raw.charAt(i);
            if (c == '{') {
                if (lit.length() > 0) {
                    emit(Op.LOAD_CONST, lit.toString());
                    if (parts > 0) emit(Op.BINARY_OP, "+");
                    parts++;
                    lit.setLength(0);
                }
                int depth = 1;
                int start = ++i;
                while (i < raw.length() && depth > 0) {
                    if (raw.charAt(i) == '{') depth++;
                    else if (raw.charAt(i) == '}') depth--;
                    if (depth > 0) i++;
                }
                String exprSrc = raw.substring(start, i);
                if (i < raw.length()) i++; // skip '}'
                // Compile inner expression and coerce to str
                emit(Op.LOAD_NAME, "str");
                PyCompiler sub = new PyCompiler(PyLexer.tokenize(exprSrc), false);
                sub.parseExpr();
                this.code.addAll(sub.code);
                emit(Op.CALL, new PyBytecode.CallSpec(1, List.of()));
                if (parts > 0) emit(Op.BINARY_OP, "+");
                parts++;
            } else {
                lit.append(c);
                i++;
            }
        }
        if (lit.length() > 0 || parts == 0) {
            emit(Op.LOAD_CONST, lit.toString());
            if (parts > 0) emit(Op.BINARY_OP, "+");
        }
    }

    private int emit(Op op, Object arg) {
        int idx = code.size();
        code.add(new Instr(op, arg, peek().line()));
        return idx;
    }

    private void patch(int idx, int targetIp) {
        Instr old = code.get(idx);
        code.set(idx, new Instr(old.op(), targetIp, old.line()));
    }

    private boolean isAssignOp(Type t) {
        return t == Type.EQ || t == Type.PLUS_EQ || t == Type.MINUS_EQ || t == Type.STAR_EQ || t == Type.SLASH_EQ;
    }

    private void consumeNewlineOrEof() {
        if (check(Type.NEWLINE)) advance();
    }

    private boolean match(Type type) {
        if (check(type)) {
            advance();
            return true;
        }
        return false;
    }

    private Token consume(Type type, String msg) {
        if (check(type)) return advance();
        throw error(msg + " (got '" + peek().text() + "')");
    }

    private boolean check(Type type) {
        return peek().type() == type;
    }

    private Token advance() {
        if (pos < tokens.size() - 1) pos++;
        return tokens.get(pos - 1);
    }

    private Token peek() {
        return tokens.get(pos);
    }

    private Token peekNext() {
        return pos + 1 < tokens.size() ? tokens.get(pos + 1) : tokens.get(tokens.size() - 1);
    }

    private Token previous() {
        return tokens.get(pos - 1);
    }

    private PyException error(String msg) {
        return new PyException("SyntaxError (line " + peek().line() + "): " + msg);
    }
}
