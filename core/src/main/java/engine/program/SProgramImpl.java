package engine.program;

import engine.instruction.SInstruction;
import engine.instruction.HasTarget;
import engine.instruction.synthetic.QuoteInstruction;
import engine.instruction.synthetic.JumpEqualFunctionInstruction;
import engine.label.FixedLabel;
import engine.label.Label;
import engine.label.UserLabel;

import java.util.*;

/** Concrete program model with optional function catalog (for Exercise 2). */
public final class SProgramImpl implements SProgram {
    private final String name;
    private final List<SInstruction> instructions;
    private final Map<String, SProgram> functions;

    public SProgramImpl(String name, List<SInstruction> instructions) {
        this(name, instructions, Collections.emptyMap());
    }

    public SProgramImpl(String name, List<SInstruction> instructions, Map<String, SProgram> functions) {
        this.name = Objects.requireNonNull(name, "name");
        this.instructions = List.copyOf(Objects.requireNonNull(instructions, "instructions"));
        this.functions = functions == null ? Map.of() : Map.copyOf(functions);
    }

    @Override
    public String name() { return name; }

    @Override
    public List<SInstruction> instructions() { return instructions; }

    @Override
    public Map<String, SProgram> functions() { return functions; }

    /** Structural validation:
     *  - No duplicate user labels
     *  - All jump targets (UserLabel) exist
     *  - QUOTE / JUMP_EQUAL_FUNCTION reference existing functions
     */
    @Override
    public void validate() {
        // Collect defined labels
        Set<String> defined = new HashSet<>();
        for (SInstruction ins : instructions) {
            Label l = ins.lineLabel();
            if (l instanceof UserLabel) {
                String nm = ((UserLabel) l).labelName();
                if (!defined.add(nm)) {
                    throw new IllegalStateException("Duplicate label: " + nm);
                }
            }
        }
        // Validate jump targets
        for (SInstruction ins : instructions) {
            if (ins instanceof HasTarget) {
                Label t = ((HasTarget) ins).target();
                if (t == null || t == FixedLabel.EMPTY || t == FixedLabel.EXIT) continue;
                if (t instanceof UserLabel) {
                    String nm = ((UserLabel) t).labelName();
                    if (!defined.contains(nm)) {
                        throw new IllegalStateException("Unknown jump target: " + nm);
                    }
                } else {
                    throw new IllegalStateException("Unsupported target label type: " + t);
                }
            }
        }
        // Validate function references (Exercise 2)
        if (functions != null && !functions.isEmpty()) {
            Set<String> names = functions.keySet();
            for (SInstruction ins : instructions) {
                if (ins instanceof QuoteInstruction) {
                    String fn = ((QuoteInstruction) ins).getFunctionName();
                    if (!names.contains(fn)) {
                        throw new IllegalStateException("Unknown function in QUOTE: " + fn);
                    }
                } else if (ins instanceof JumpEqualFunctionInstruction) {
                    String fn = ((JumpEqualFunctionInstruction) ins).getFunctionName();
                    if (!names.contains(fn)) {
                        throw new IllegalStateException("Unknown function in JUMP_EQUAL_FUNCTION: " + fn);
                    }
                }
            }
        }
    }
}
