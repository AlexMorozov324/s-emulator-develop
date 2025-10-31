package engine.io;

import engine.instruction.SInstruction;
import engine.instruction.synthetic.JumpEqualFunctionInstruction;
import engine.instruction.synthetic.QuoteInstruction;
import engine.program.SProgram;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.*;

public class XmlProgramParserJaxbV2 extends XmlProgramParserJaxb {
    private final XmlProgramLoaderV2 loader = new XmlProgramLoaderV2();

    @Override
    public SProgram parse(InputStream in) {
        try {
            SProgram p = loader.parse(in);
            validateFunctionsConnectivity(p);
            return p;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to parse S-Program (InputStream): " + e.getMessage(), e);
        }
    }

    @Override
    public SProgram parse(Path path) {
        try {
            SProgram p = loader.parse(path);
            validateFunctionsConnectivity(p);
            return p;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to parse S-Program (Path): " + e.getMessage(), e);
        }
    }

  
    private static void validateFunctionsConnectivity(SProgram root) {
        if (root == null) {
            throw new IllegalArgumentException("No program content.");
        }
        Map<String, SProgram> funcs = root.functions();
        Map<String, SProgram> functions = (funcs == null) ? Map.of() : funcs;

        Deque<SProgram> stack = new ArrayDeque<>();
        Set<SProgram> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        stack.push(root);

        while (!stack.isEmpty()) {
            SProgram cur = stack.pop();
            if (!seen.add(cur)) continue;

            for (SInstruction ins : cur.instructions()) {
                if (ins instanceof QuoteInstruction qi) {
                    String fname = nullToEmpty(qi.getFunctionName());
                    if (!functions.containsKey(fname)) {
                        String where = programNameOrDefault(cur, root);
                        String msg = "Unknown function referenced by QUOTE: '" + fname + "'"
                                + (where.isEmpty() ? "" : " (in program '" + where + "')")
                                + ". Make sure it exists under <Functions> in the XML.";
                        throw new IllegalArgumentException(msg);
                    }
                } else if (ins instanceof JumpEqualFunctionInstruction jef) {
                    String fname = nullToEmpty(jef.getFunctionName());
                    if (!functions.containsKey(fname)) {
                        String where = programNameOrDefault(cur, root);
                        String msg = "Unknown function referenced by JUMP_EQUAL_FUNCTION: '" + fname + "'"
                                + (where.isEmpty() ? "" : " (in program '" + where + "')")
                                + ". Make sure it exists under <Functions> in the XML.";
                        throw new IllegalArgumentException(msg);
                    }
                }
            }

            for (SProgram f : functions.values()) {
                if (f != null) stack.push(f);
            }
        }
    }

    private static String nullToEmpty(String s) { return (s == null) ? "" : s; }

    private static String programNameOrDefault(SProgram p, SProgram root) {
        try {
            String n = p.name();
            if (n != null && !n.isBlank()) return n;
        } catch (Throwable ignored) { }
        return (p == root) ? "(main)" : "";
    }
}
