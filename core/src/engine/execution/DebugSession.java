package engine.execution;

import engine.instruction.SInstruction;
import engine.label.FixedLabel;
import engine.label.Label;
import engine.label.UserLabel;
import engine.program.SProgram;
import engine.variable.Variable;

import java.util.*;


public final class DebugSession {

    private final SProgram program;
    private final List<SInstruction> instructions;
    private final Map<String, Integer> labelIndex;

  
    private ExecutionContext ctx;
    private int ip;
    private boolean finished;


    private Map<Variable, Long> snapshotAfterStep = Collections.emptyMap();
    private Map<Variable, Long> prevSnapshot = Collections.emptyMap();
    private Map<Variable, Long> lastDeltas = Collections.emptyMap();

    public DebugSession(SProgram program) {
        this.program = Objects.requireNonNull(program, "program");
        this.instructions = program.instructions();
        this.labelIndex = indexLabels(instructions);
        this.ip = 0;
        this.finished = false;
    }

    private static Map<String, Integer> indexLabels(List<SInstruction> ins) {
        Map<String, Integer> map = new HashMap<>();
        for (int i = 0; i < ins.size(); i++) {
            Label l = ins.get(i).lineLabel();
            if (l instanceof UserLabel) {
                map.put(((UserLabel) l).labelName(), i);
            }
        }
        return map;
    }

    public void start(Long... inputs) {
        this.ctx = new ExecutionContext();
        List<Long> in = new ArrayList<>();
        if (inputs != null) {
            for (Long v : inputs) in.add(v == null ? 0L : Math.max(0L, v));
        }
        ctx.initializeInputs(in.toArray(new Long[0]));
        this.ip = 0;
        this.finished = instructions.isEmpty();
        this.prevSnapshot = new LinkedHashMap<>(ctx.snapshot());
        this.snapshotAfterStep = this.prevSnapshot;
        this.lastDeltas = Collections.emptyMap();
    }

    public boolean step() {
        if (finished) return false;
        if (ip < 0 || ip >= instructions.size()) {
            finished = true;
            return false;
        }

        SInstruction cur = instructions.get(ip);
        Label next = cur.execute(ctx);

        // advance IP
        if (next == FixedLabel.EXIT) {
            finished = true;
        } else if (next == null || next == FixedLabel.EMPTY) {
            ip++;
        } else if (next instanceof UserLabel) {
            Integer j = labelIndex.get(((UserLabel) next).labelName());
            if (j == null) throw new IllegalStateException("Unknown label: " + ((UserLabel) next).labelName());
            ip = j;
        } else {
            throw new IllegalStateException("Unsupported label returned: " + next);
        }

        // compute deltas
        Map<Variable, Long> now = new LinkedHashMap<>(ctx.snapshot());
        Map<Variable, Long> deltas = new LinkedHashMap<>();
        for (Map.Entry<Variable, Long> e : now.entrySet()) {
            Long before = prevSnapshot.get(e.getKey());
            long prev = before == null ? 0L : before;
            long curVal = e.getValue() == null ? 0L : e.getValue();
            if (curVal != prev) {
                deltas.put(e.getKey(), curVal - prev);
            }
        }
        for (Map.Entry<Variable, Long> e : prevSnapshot.entrySet()) {
            if (!now.containsKey(e.getKey())) {
                // theoretically shouldn't happen; keep for completeness
                deltas.put(e.getKey(), -e.getValue());
            }
        }

        this.prevSnapshot = now;
        this.snapshotAfterStep = now;
        this.lastDeltas = deltas;

        // clamp finished if IP out of range
        if (ip < 0 || ip >= instructions.size()) finished = true;

        return !finished;
    }

    public void stop() {
        finished = true;
    }

    public boolean isFinished() {
        return finished;
    }

    public int currentIp() {
        return ip;
    }

    public SInstruction currentInstruction() {
        if (finished || ip < 0 || ip >= instructions.size()) return null;
        return instructions.get(ip);
    }

    public long cycles() {
        return ctx == null ? 0L : ctx.cycles();
    }

    public Map<Variable, Long> snapshot() {
        return snapshotAfterStep;
    }

    public Map<Variable, Long> lastDeltas() {
        return lastDeltas;
    }
}
