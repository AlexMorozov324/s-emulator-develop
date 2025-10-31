package engine.instruction.synthetic;

import engine.execution.ExecutionContext;
import engine.instruction.InstructionKind;
import engine.instruction.SInstruction;
import engine.label.FixedLabel;
import engine.label.Label;
import engine.label.UserLabel;
import engine.variable.Variable;

import java.util.Objects;


public final class QuoteInstruction implements SInstruction {

    private final Label lineLabel;
    private final Variable variable;     
    private final String functionName;   
    private final String argsCsv;        

    public QuoteInstruction(Label lineLabel, Variable variable, String functionName, String argsCsv) {
        this.lineLabel = (lineLabel == null) ? FixedLabel.EMPTY : lineLabel;
        this.variable = Objects.requireNonNull(variable, "variable");
        this.functionName = Objects.requireNonNull(functionName, "functionName");
        this.argsCsv = (argsCsv == null) ? "" : argsCsv.trim();
    }

    

    @Override
    public InstructionKind kind() { return InstructionKind.SYNTHETIC; }

    @Override
    public Label lineLabel() { return lineLabel; }

    @Override
    public Variable variable() { return variable; }

    @Override
    public int cycles() { return 5; }

    @Override
    public String render() {
        StringBuilder sb = new StringBuilder();
        sb.append(variable.name()).append(" <- (").append(functionName);
        if (!argsCsv.isEmpty()) {
            sb.append(",").append(argsCsv);
        }
        sb.append(")");
        return sb.toString();
    }

    
    @Override
    public Label execute(ExecutionContext ctx) {
        ctx.addCycles((int) cycles());
        throw new UnsupportedOperationException(
                "QUOTE requires either expansion or a runtime function resolver. " +
                "Run with sufficient expansion degree or wire runtime QUOTE support."
        );
    }

    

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
        return (labelToString(lineLabel).isEmpty() ? "" : ("[" + labelToString(lineLabel) + "] "))
                + render();
    }
}
