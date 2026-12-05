import com.pycraft.vm.PyCompiler;
import com.pycraft.vm.PyVM;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class TestVM {
    public static void main(String[] args) {
        List<String> out = new ArrayList<>();
        String script = """
                # 1. Default & keyword args + tuples
                class Box:
                    def __init__(self, pos=(0, 0), label="box"):
                        self.pos = pos
                        self.label = label
                    def info(self, prefix=">"):
                        return f"{prefix}{self.label}@{self.pos[0]},{self.pos[1]}"

                b = Box(label="crate", pos=(3, 7))
                print(b.info())

                # 2. Slicing & list.copy() & del
                s = "./hello/"
                print(s[2:-1])
                arr = [10, 20, 30]
                arr2 = arr.copy()
                del arr2[1]
                print(arr2)

                # 3. globals() & type(x) == int
                globals()["score"] = 42
                print(score)
                print(type(score) == int)

                # 4. Local .py module import + as alias
                import helper as H
                print(H.double(21))
                """;

        PyVM vm = new PyVM(PyCompiler.compile(script), out::add, Map.of());
        vm.setModuleLoader(name -> name.equals("helper") ? "def double(x):\n    return x * 2\n" : null);
        PyVM.State st = vm.step(1000);
        if (st != PyVM.State.FINISHED) {
            throw new AssertionError("Expected FINISHED, got " + st + " (" + vm.getErrorMessage() + ")");
        }

        List<String> expected = List.of(">crate@3,7", "hello", "[10, 30]", "42", "True", "42");
        if (!out.equals(expected)) {
            throw new AssertionError("Expected " + expected + " but got " + out);
        }

        System.out.println("ALL OPTION-A IDIOM TESTS PASSED: " + out);
    }
}
