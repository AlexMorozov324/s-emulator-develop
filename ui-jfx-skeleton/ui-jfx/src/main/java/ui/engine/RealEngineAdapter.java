package ui.engine;

import ui.MainController.HistoryVM;
import ui.MainController.InstructionVM;

import java.nio.file.Path;
import java.util.*;

// core
import engine.execution.ExecutionContext;
import engine.execution.ProgramExecutor;
import engine.execution.ProgramExecutorImpl;
import engine.execution.ProgramExpander;
import engine.execution.SimpleProgramExpander;
import engine.execution.SimpleProgramExpander.TraceFrame;
import engine.io.XmlProgramParserJaxbV2;
import engine.program.SProgram;
import engine.instruction.SInstruction;
import engine.instruction.InstructionKind;
import engine.instruction.synthetic.QuoteInstruction;
import engine.instruction.synthetic.JumpEqualFunctionInstruction;
import engine.label.FixedLabel;
import engine.label.Label;
import engine.label.UserLabel;
import engine.variable.Variable;
import engine.variable.VariableType;

public class RealEngineAdapter implements EngineAdapter {

    // ===== מצב כללי להצגה =====
    private String programName = "No program loaded";
    private int maxDegree = 2;          // יתעדכן דינמית
    private int curDegree = 0;
    private int cycles = 0;

    private final Map<String,Integer> vars = new LinkedHashMap<>();
    private final List<InstructionVM> prog = new ArrayList<>();

    private final Map<String, List<HistoryVM>> historyByProgram = new LinkedHashMap<>();

    // ===== core: parsing / expand / execute =====
    private final XmlProgramParserJaxbV2 parser = new XmlProgramParserJaxbV2();
    private final SimpleProgramExpander expander = new SimpleProgramExpander();

    private SProgram original;               
    private Map<String,SProgram> functions = Map.of(); 
    private String selectedProgramName = "(main)";

    private SProgram expanded;
    private final List<SInstruction> expandedList = new ArrayList<>();

    private ProgramExecutor executor;             // לריצות מלאות (Run)

    private List<Long> lastInputs = List.of(0L, 0L);

    // ===== Debug session state =====
    private boolean dbgActive = false;
    private int dbgIp = 0;
    private ExecutionContext dbgCtx = null;
    private SProgram dbgProg = null;

    // ===== Utils =====
    private static String labelText(Label l) {
        if (l == null || l == FixedLabel.EMPTY || l == FixedLabel.EXIT) return "";
        if (l instanceof UserLabel ul) return ul.labelName();
        return l.toString();
    }
    private static String kindText(InstructionKind k) { return (k == InstructionKind.BASIC) ? "B" : "S"; }

    private SProgram selectedProgram() {
        if (original == null) return null;
        if ("(main)".equals(selectedProgramName) || selectedProgramName == null || selectedProgramName.isBlank()) {
            return original;
        }
        SProgram f = functions.get(selectedProgramName);
        return (f != null) ? f : original;
    }

    private int computeMaxDegreeFor(SProgram base) {
        if (base == null) return 0;

        try {
            var m = SimpleProgramExpander.class.getMethod("maxSupportedDegree", SProgram.class);
            SimpleProgramExpander probe = new SimpleProgramExpander();
            Object ret = m.invoke(probe, base);
            if (ret instanceof Integer mi) return Math.max(0, mi);
        } catch (Throwable ignored) {
        }

        final int HARD_CAP = 15;
        SimpleProgramExpander probe = new SimpleProgramExpander();
        int d = 0;
        SProgram cur = base;
        while (d < HARD_CAP) {
            boolean hasSynthetic = cur.instructions().stream()
                    .anyMatch(ins -> ins.kind() == InstructionKind.SYNTHETIC);
            if (!hasSynthetic) break;
            d++;
            cur = probe.expand(base, d);
        }
        return d;
    }

    // ===== EngineAdapter =====
    @Override
    public void loadProgram(Path xmlPath) {
        try {
            original = parser.parse(xmlPath);
            programName = xmlPath.getFileName().toString();

            Map<String,SProgram> fn = original.functions();
            functions = (fn == null) ? Map.of() : new LinkedHashMap<>(fn);
            validateFunctions(original);

            curDegree = 0;
            cycles = 0;
            vars.clear();
            historyByProgram.clear();
            lastInputs = List.of(0L, 0L);
            selectedProgramName = "(main)";
            endDebug();

            rebuildExpanded();

        } catch (Exception ex) {
            original = null;
            functions = Map.of();
            expanded = null;
            prog.clear();
            expandedList.clear();
            historyByProgram.clear();
            throw new RuntimeException("Failed to load program: " + ex.getMessage(), ex);
        }
    }

    private void validateFunctions(SProgram root) {
        Map<String, SProgram> fns = root.functions() == null ? Map.of() : root.functions();

        validateProgramCalls("main program", root, fns);

        for (Map.Entry<String,SProgram> e : fns.entrySet()) {
            validateProgramCalls("function '" + e.getKey() + "'", e.getValue(), fns);
        }
    }

    private static void validateProgramCalls(String where, SProgram p, Map<String,SProgram> functions) {
        for (SInstruction ins : p.instructions()) {
            if (ins instanceof QuoteInstruction qi) {
                String fname = qi.getFunctionName();
                if (!functions.containsKey(fname)) {
                    throw new IllegalArgumentException("Unknown function '" + fname + "' referenced from " + where + ".");
                }
            } else if (ins instanceof JumpEqualFunctionInstruction jef) {
                String fname = jef.getFunctionName();
                if (!functions.containsKey(fname)) {
                    throw new IllegalArgumentException("Unknown function '" + fname + "' referenced from " + where + " (in JEF).");
                }
            }
        }
    }

    /** בניית expanded לפי curDegree וה־selectedProgramName, מילוי prog/mapping, הכנת executor. */
    private void rebuildExpanded() {
        if (original == null) return;

        SProgram base = selectedProgram();
        if (base == null) base = original;

        int dynMax = computeMaxDegreeFor(base);
        if (dynMax != maxDegree) {
            maxDegree = dynMax;
        }
        if (curDegree > maxDegree) {
            curDegree = maxDegree;
        }
        if (curDegree < 0) curDegree = 0;

        expanded = expander.expand(base, curDegree);

        expandedList.clear();
        prog.clear();

        List<SInstruction> list = expanded.instructions();
        int idx = 1;
        for (SInstruction si : list) {
            String type  = kindText(si.kind());
            String label = labelText(si.lineLabel());
            String text  = si.render();
            int cyc      = si.cycles();
            prog.add(new InstructionVM(idx++, type, label, text, cyc));
            expandedList.add(si);
        }

        executor = new ProgramExecutorImpl(expanded);

        vars.clear();
        vars.put("x1", 0);
        vars.put("x2", 0);
        vars.put("y",  0);

        endDebug();
    }

    @Override public String getProgramName() { return programName; }

    @Override
    public int getMaxDegree() {
        SProgram base = selectedProgram();
        int dyn = computeMaxDegreeFor(base);
        maxDegree = Math.max(0, dyn);
        return maxDegree;
    }

    @Override public int getCurrentDegree() { return curDegree; }

    @Override
    public void expandToDegree(int degree) {
        int cap = getMaxDegree();
        curDegree = Math.max(0, Math.min(degree, cap));
        rebuildExpanded();
    }
    @Override public void expandMinus() { expandToDegree(curDegree - 1); }
    @Override public void expandPlus()  { expandToDegree(curDegree + 1); }

    @Override public List<InstructionVM> getCurrentProgram() { return new ArrayList<>(prog); }

    public List<String> listSelectablePrograms() {
        List<String> out = new ArrayList<>();
        out.add("(main)");
        if (functions != null && !functions.isEmpty()) {
            out.addAll(functions.keySet());
        }
        return out;
    }

    public void setSelectedProgramByName(String name) {
        if (name == null || name.isBlank() || "(main)".equals(name) || !functions.containsKey(name)) {
            selectedProgramName = "(main)";
        } else {
            selectedProgramName = name;
        }
        rebuildExpanded();
    }

    // ===== Run (מלא) =====
    @Override
    public void runOnce(String csv) {
        long a = 0, b = 0;
        if (csv != null && !csv.isBlank()) {
            String[] p = csv.split(",");
            if (p.length > 0) try { a = Long.parseLong(p[0].trim()); } catch (Exception ignored) {}
            if (p.length > 1) try { b = Long.parseLong(p[1].trim()); } catch (Exception ignored) {}
        }
        lastInputs = List.of(a, b);

        long y = (executor == null) ? 0 : executor.run(a, b);
        cycles = (int) (executor == null ? 0 : executor.cycles());

        LinkedHashMap<String, Integer> orderedVars = new LinkedHashMap<>();
        if (executor != null) {
            for (var e : executor.lastVariablesOrdered().entrySet()) {
                orderedVars.put(e.getKey(), Math.toIntExact(e.getValue()));
            }
        }

        vars.clear();
        vars.putAll(orderedVars);

        String contextKey = selectedProgramName == null ? "(main)" : selectedProgramName;
        List<HistoryVM> list = historyByProgram.computeIfAbsent(contextKey, k -> new ArrayList<>());
        int runId = list.size() + 1;

        list.add(new HistoryVM(
                runId,
                curDegree + " / " + getMaxDegree(),
                a + "," + b,
                Math.toIntExact(y),
                cycles,
                new LinkedHashMap<>(orderedVars) 
        ));

        endDebug();
    }

    @Override public int getCycles() { return cycles; }

    @Override
    public Map<String, Integer> getVariables() { return new LinkedHashMap<>(vars); }

    @Override
    public List<HistoryVM> getHistory() {
        String contextKey = selectedProgramName == null ? "(main)" : selectedProgramName;
        List<HistoryVM> list = historyByProgram.get(contextKey);
        return (list == null) ? new ArrayList<>() : new ArrayList<>(list);
    }

    // ===== Debugger =====
    @Override
    public void debugStart() {
        if (expanded == null) rebuildExpanded();
        dbgProg = expanded;
        dbgCtx = new ExecutionContext();
        Long[] arr = lastInputs.toArray(new Long[0]);
        dbgCtx.initializeInputs(arr);
        dbgCtx.buildLabelIndex(dbgProg);

        dbgIp = 0;
        dbgActive = true;
        syncVarsFromContext(dbgCtx);
        cycles = (int) dbgCtx.cycles();
    }

    @Override
    public void debugStep() {
        if (!dbgActive || dbgProg == null || dbgCtx == null) return;
        if (dbgIp < 0 || dbgIp >= dbgProg.instructions().size()) { endDebug(); return; }

        SInstruction ins = dbgProg.instructions().get(dbgIp);
        dbgCtx.setIp(dbgIp);

        Label next = ins.execute(dbgCtx);
        if (next == FixedLabel.EXIT) {
            endDebug();
        } else if (next == FixedLabel.EMPTY) {
            dbgIp++;
            if (dbgIp >= dbgProg.instructions().size()) endDebug();
        } else {
            int j = dbgCtx.resolveLabel(next);
            if (j == -1) {
                endDebug();
            } else {
                dbgIp = j;
            }
        }

        cycles = (int) dbgCtx.cycles();
        syncVarsFromContext(dbgCtx);
    }

    @Override
    public void debugResume() {
        if (!dbgActive) return;
        int guard = 1_000_000;
        while (dbgActive && guard-- > 0) {
            debugStep();
        }
    }

    @Override
    public void debugStop() {
        endDebug();
    }

    private void endDebug() {
        dbgActive = false;
        dbgIp = 0;
        dbgCtx = null;
        dbgProg = null;
    }

    // מיפוי מצב ה-ExecutionContext לטבלת המשתנים היפה של ה-UI
    private void syncVarsFromContext(ExecutionContext ctx) {
        Map<Variable, Long> snap = ctx.snapshot();

        Map<String, Integer> ordered = new LinkedHashMap<>();

        long y = snap.getOrDefault(new Variable("y", VariableType.RESULT), 0L);
        ordered.put("y", safeI(y));

        for (int i = 0; i < lastInputs.size(); i++) {
            String name = "x" + (i + 1);
            long xv = snap.getOrDefault(new Variable(name, VariableType.INPUT), 0L);
            ordered.put(name, safeI(xv));
        }

        snap.entrySet().stream()
                .filter(e -> e.getKey().type() == VariableType.TEMP)
                .sorted(Comparator.comparing(e -> e.getKey().name()))
                .forEach(e -> ordered.put(e.getKey().toString(), safeI(e.getValue())));

        vars.clear();
        vars.putAll(ordered);
    }

    private static int safeI(long v) {
        if (v > Integer.MAX_VALUE) return Integer.MAX_VALUE;
        if (v < Integer.MIN_VALUE) return Integer.MIN_VALUE;
        return (int) v;
    }

    // ===== Lineage API לצידון השמאלי התחתון =====
    @Override
    public List<InstructionVM> lineageOfRow(int rowIndex) {
        List<InstructionVM> out = new ArrayList<>();
        if (rowIndex < 0 || rowIndex >= expandedList.size()) return out;

        SInstruction sel = expandedList.get(rowIndex);
        List<TraceFrame> chain = expander.lineageOf(sel);
        if (chain == null || chain.isEmpty()) return out;

        int i = 1;
        for (TraceFrame f : chain) {
            out.add(new InstructionVM(
                    i++,
                    (f.kind == 'B' ? "B" : "S"),
                    (f.label == null ? "" : f.label),
                    (f.text == null ? "" : f.text),
                    (int) f.cycles
            ));
        }
        return out;
    }
}
