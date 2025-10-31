package engine.execution;

import engine.instruction.SInstruction;
import engine.instruction.synthetic.JumpEqualFunctionInstruction;
import engine.instruction.synthetic.QuoteInstruction;
import engine.label.FixedLabel;
import engine.label.Label;
import engine.program.SProgram;
import engine.variable.Variable;
import engine.variable.VariableType;

import java.util.*;


public final class ProgramExecutorImpl implements ProgramExecutor {

    // ---- Safety knobs ----
    private static final int MAX_AUTO_EXPANSIONS = 10;        // how many expand passes at most before running
    private static final long MAX_STEPS          = 100_000_000; // execution step guard

    private final SProgram program; 
    private long lastCycles = 0;

    private Map<Variable, Long> lastSnapshot = Collections.emptyMap();
    private Map<String, Long> lastSnapshotPretty = Collections.emptyMap();
    private List<Long> lastInputs = Collections.emptyList();

    private final ProgramExpander expander = new SimpleProgramExpander();

    public ProgramExecutorImpl(SProgram program) {
        if (program == null) throw new IllegalArgumentException("ProgramExecutorImpl got null program.");
        this.program = program;
    }

    @Override
    public long run(Long... inputs) {
        program.validate();

        SProgram cur = program;
        int passes = 0;
        while (containsQuoteOrJef(cur) && passes < MAX_AUTO_EXPANSIONS) {
            cur = expander.expand(cur, 1);
            passes++;
        }
        if (containsQuoteOrJef(cur)) {
            throw new UnsupportedOperationException(
                    "Program still contains QUOTE/JUMP_EQUAL_FUNCTION after "
                    + passes + " expansion passes. Increase MAX_AUTO_EXPANSIONS or raise UI degree.");
        }

        ExecutionContext ctx = new ExecutionContext();
        ctx.initializeInputs(inputs);
        ctx.buildLabelIndex(cur);

        int ip = 0;
        long steps = 0;
        List<SInstruction> insns = cur.instructions();

        while (ip >= 0 && ip < insns.size()) {
            if (++steps > MAX_STEPS) {
                throw new IllegalStateException(
                        "Execution aborted: exceeded max steps (" + MAX_STEPS + "). "
                                + "This likely indicates an infinite loop for the given inputs.");
            }

            ctx.setIp(ip);
            SInstruction ins = insns.get(ip);

            Label next = ins.execute(ctx); 
            if (next == FixedLabel.EXIT) break;

            if (next == FixedLabel.EMPTY) {
                ip++;
            } else {
                int j = ctx.resolveLabel(next);
                if (j == -1) break; 
                ip = j;
            }
        }

        lastCycles = ctx.cycles();
        lastSnapshot = new HashMap<>(ctx.snapshot());
        lastSnapshotPretty = buildOrderedView(lastSnapshot);
        lastInputs = ctx.providedInputs();

        return lastSnapshot.getOrDefault(new Variable("y", VariableType.RESULT), 0L);
    }

    @Override public long cycles() { return lastCycles; }
    @Override public List<Long> lastProvidedInputs() { return lastInputs; }

    public Map<Variable, Long> lastVariablesRaw() { return lastSnapshot; }

    @Override
    public Map<String, Long> lastVariablesOrdered() {
        Map<String, Long> ordered = new LinkedHashMap<>();

        ordered.put("y", lastSnapshot.getOrDefault(new Variable("y", VariableType.RESULT), 0L));

        for (int i = 0; i < lastInputs.size(); i++) {
            ordered.put("x" + (i + 1), lastInputs.get(i));
        }

        lastSnapshot.entrySet().stream()
                .filter(e -> e.getKey().type() == VariableType.TEMP)
                .sorted(Comparator.comparing(e -> e.getKey().name()))
                .forEach(e -> ordered.put(e.getKey().toString(), e.getValue()));

        return ordered;
    }

    // ---- Helpers ----

    private static boolean containsQuoteOrJef(SProgram p) {
        for (SInstruction ins : p.instructions()) {
            if (ins instanceof QuoteInstruction || ins instanceof JumpEqualFunctionInstruction) return true;
        }
        return false;
    }

    private static Map<String, Long> buildOrderedView(Map<Variable, Long> snap) {
        List<Map.Entry<Variable, Long>> list = new ArrayList<>(snap.entrySet());

        Comparator<Map.Entry<Variable, Long>> cmp =
                Comparator.<Map.Entry<Variable, Long>>comparingInt(e -> {
                            VariableType t = e.getKey().type();
                            if (t == VariableType.RESULT) return 0; 
                            if (t == VariableType.INPUT)  return 1; 
                            if (t == VariableType.TEMP)   return 2; 
                            return 3;
                        })
                        .thenComparingInt((Map.Entry<Variable, Long> e) -> extractIndex(e.getKey().name()))
                        .thenComparing((Map.Entry<Variable, Long> e) -> e.getKey().name());

        list.sort(cmp);

        Map<String, Long> ordered = new LinkedHashMap<>();
        for (var e : list) ordered.put(e.getKey().name(), e.getValue());
        return ordered;
    }

    private static int extractIndex(String name) {
        int i = name.length() - 1;
        while (i >= 0 && Character.isDigit(name.charAt(i))) i--;
        if (i == name.length() - 1) return 0;
        try { return Integer.parseInt(name.substring(i + 1)); }
        catch (Exception ignored) { return 0; }
    }
}
