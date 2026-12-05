package com.pycraft.vm;

import java.util.List;

public final class PyBytecode {

    public enum Op {
        LOAD_CONST,
        LOAD_NAME,
        STORE_NAME,
        DEL_NAME,
        LOAD_ATTR,
        STORE_ATTR,
        LOAD_INDEX,
        STORE_INDEX,
        DEL_INDEX,
        LOAD_SLICE,
        BUILD_LIST,
        BUILD_DICT,
        BINARY_OP,
        UNARY_OP,
        POP,
        PRINT_EXPR,
        JUMP,
        JUMP_IF_FALSE,
        JUMP_IF_TRUE_OR_POP,
        JUMP_IF_FALSE_OR_POP,
        SETUP_TRY,
        POP_TRY,
        RAISE,
        GET_ITER,
        FOR_ITER,
        CALL,
        MAKE_FUNC,
        MAKE_CLASS,
        RETURN,
        IMPORT
    }

    public record Instr(Op op, Object arg, int line) {}

    public record FunctionDef(String name, List<String> params, int defaultCount, List<Instr> code) {}

    public record CallSpec(int posCount, List<String> kwNames) {}

    public record ClassDef(String name, List<Instr> bodyCode) {}
}
