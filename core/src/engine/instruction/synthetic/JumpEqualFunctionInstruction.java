package engine.instruction.synthetic;

import engine.execution.ExecutionContext;
import engine.instruction.HasTarget;
import engine.instruction.InstructionKind;
import engine.instruction.SInstruction;
import engine.label.FixedLabel;
import engine.label.Label;
import engine.label.UserLabel;
import engine.variable.Variable;

import java.util.Objects;


public final class JumpEqualFunctionInstruction implements SInstruction, HasTarget {

    private final Label lineLabel;
    private final Variable variable;     
    private final Label target;          
    private final String functionName;   
    private final String argsCsv;        

    public JumpEqualFunctionInstruction(Label lineLabel,
                                        Variable variable,
                                        String functionName,
                                        String argsCsv,
                                        Label target) {
        this.lineLabel = (lineLabel == null) ? FixedLabel.EMPTY : lineLabel;
        this.variable = Objects.requireNonNull(variable, "variable");
        this.functionName = Objects.requireNonNull(functionName, "functionName");
        this.argsCsv = (argsCsv == null) ? "" : argsCsv.trim();
        this.target = Objects.requireNonNull(target, "target");
    }

    

    @Override
    public InstructionKind kind() { return InstructionKind.SYNTHETIC; }

    @Override
    public Label lineLabel() { return lineLabel; }

    @Override
    public Variable variable() { return variable; }

    @Override
    public int cycles() { return 6; }

    @Override
    public String render() {
        return "IF " + variable.name() + " = (" + functionName +
                (argsCsv.isEmpty() ? "" : ("," + argsCsv)) +
                ") GOTO " + labelToString(target);
    }

   
    @Override
    public Label execute(ExecutionContext ctx) {
        ctx.addCycles((int) cycles());
        throw new UnsupportedOperationException(
                "JUMP_EQUAL_FUNCTION requires either expansion or a runtime function resolver. " +
                "Run with sufficient expansion degree or wire runtime JEF support."
        );
    }

    
    @Override
    public Label target() { return target; }

    
    public String getFunctionName() { return functionName; }
    public String getArgsCsv() { return argsCsv; }

    
    private static String labelToString(Label l) {
        if (l == null || l == FixedLabel.EMPTY) return "";
        if (l == FixedLabel.EXIT) return "EXIT";
        if (l instanceof UserLabel ul) return ul.labelName();
        return l.toString();
    }

    @Override
    public String toString() {
        String ll = labelToString(lineLabel);
        return (ll.isEmpty() ? "" : ("[" + ll + "] ")) + render();
    }
}
