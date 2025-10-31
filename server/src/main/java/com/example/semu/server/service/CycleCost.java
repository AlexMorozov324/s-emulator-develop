package com.example.semu.server.service;

import engine.instruction.SInstruction;
import engine.instruction.synthetic.JumpEqualFunctionInstruction;


public final class CycleCost {

    private CycleCost() {}

    public static int costOf(SInstruction ins) {
        if (ins == null) return 0;

        // טיפוסים "בטוחים" שיש לנו:
        if (ins instanceof JumpEqualFunctionInstruction) {
            return 1000; // JUMP_EQUAL_FUNCTION – דרגה IV
        }

        final String n = ins.getClass().getSimpleName();

        // ---- דרגה I (5) ----
        if (equalsAny(n,
                "NeutralInstruction",
                "IncreaseInstruction",
                "DecreaseInstruction",
                "JumpNotZeroInstruction")) {
            return 5;
        }

        // ---- דרגה II (100) ----
        if (equalsAny(n,
                "ZeroVariableInstruction",
                "ConstantAssignmentInstruction",
                "GotoLabelInstruction")) {
            return 100;
        }

        // ---- דרגה III (500) ----
        if (equalsAny(n,
                "AssignmentInstruction",
                "JumpZeroInstruction")) {
            return 500;
        }

        // ---- דרגה IV (1000) ----
        if (equalsAny(n,
                "JumpEqualConstantInstruction",
                "JumpEqualVariableInstruction")) {
            return 1000;
        }

        return 5;
    }

    private static boolean equalsAny(String s, String... options) {
        for (String o : options) if (o.equals(s)) return true;
        return false;
    }
}
