package engine.execution;

import engine.instruction.InstructionKind;
import engine.instruction.SInstruction;

// BASIC
import engine.instruction.basic.DecreaseInstruction;
import engine.instruction.basic.IncreaseInstruction;
import engine.instruction.basic.JumpNotZeroInstruction;
import engine.instruction.basic.NeutralInstruction;

// SYNTHETIC
import engine.instruction.synthetic.AssignmentInstruction;
import engine.instruction.synthetic.ConstantAssignmentInstruction;
import engine.instruction.synthetic.GotoLabelInstruction;
import engine.instruction.synthetic.JumpEqualConstantInstruction;
import engine.instruction.synthetic.JumpEqualVariableInstruction;
import engine.instruction.synthetic.JumpZeroInstruction;
import engine.instruction.synthetic.ZeroVariableInstruction;
import engine.instruction.synthetic.QuoteInstruction;
import engine.instruction.synthetic.JumpEqualFunctionInstruction;

import engine.label.FixedLabel;
import engine.label.Label;
import engine.label.UserLabel;
import engine.program.SProgram;
import engine.program.SProgramImpl;
import engine.variable.Variable;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SimpleProgramExpander implements ProgramExpander {

    // === lineage frame for a single child instruction ===
    public static final class TraceFrame {
        public final int id;        // 1-based index in the program at the parent's degree
        public final char kind;     // 'B' or 'S'
        public final String label;  // label text
        public final String text;   // render()
        public final long cycles;   // cycles of that parent instruction
        public TraceFrame(int id, char kind, String label, String text, long cycles) {
            this.id = id; this.kind = kind; this.label = label; this.text = text; this.cycles = cycles;
        }
    }

    private SProgram lastProgram = null;
    private IdentityHashMap<SInstruction, List<TraceFrame>> lastLineage = new IdentityHashMap<>();

    public List<TraceFrame> lineageOf(SInstruction ins) {
        List<TraceFrame> l = lastLineage.get(ins);
        return (l == null) ? List.of() : l;
    }

    // ===== API =====
    @Override
    public SProgram expand(SProgram program, int degree) {
        if (degree <= 0) {
            this.lastProgram = program;
            this.lastLineage = new IdentityHashMap<>();
            return program;
        }

        SProgram cur = program;
        IdentityHashMap<SInstruction, List<TraceFrame>> prevLineage = new IdentityHashMap<>();

        for (int pass = 1; pass <= degree; pass++) {
            NameGen names = new NameGen(cur.instructions());
            List<SInstruction> in = cur.instructions();
            List<SInstruction> next = new ArrayList<>();
            IdentityHashMap<SInstruction, List<TraceFrame>> nextLineage = new IdentityHashMap<>();

            for (int idx = 0; idx < in.size(); idx++) {
                SInstruction ins = in.get(idx);

                String lblTxt = (ins.lineLabel() == null || ins.lineLabel() == FixedLabel.EMPTY)
                        ? "" : ins.lineLabel().labelName();
                char kindCh = (ins.kind() == InstructionKind.SYNTHETIC) ? 'S' : 'B';
                TraceFrame parent = new TraceFrame(idx + 1, kindCh, lblTxt, ins.render(), ins.cycles());

                List<TraceFrame> parentChain = prevLineage.get(ins);
                if (parentChain == null) parentChain = List.of();

                List<SInstruction> step = oneStep(cur, ins, names);
                if (step == null) step = List.of();
                step = new ArrayList<>(step);
                step.removeIf(Objects::isNull);

                if (step.isEmpty()) {
                    next.add(ins);
                    nextLineage.put(ins, parentChain);
                } else {
                    Label orig = ins.lineLabel();
                    if (orig != null && orig != FixedLabel.EMPTY) {
                        step.set(0, cloneWithLabel(step.get(0), orig));
                    }
                    for (SInstruction child : step) {
                        next.add(child);
                        ArrayList<TraceFrame> chain = new ArrayList<>();
                        chain.add(parent);
                        chain.addAll(parentChain);
                        nextLineage.put(child, chain);
                    }
                }
            }

            cur = new SProgramImpl(cur.name(), next, cur.functions());
            cur.validate();
            prevLineage = nextLineage;
        }

        this.lastProgram = cur;
        this.lastLineage = prevLineage;
        return cur;
    }

    private List<SInstruction> oneStep(SProgram program, SInstruction i, NameGen names) {
        if (i.kind() == InstructionKind.BASIC) return null;

        if (i instanceof ZeroVariableInstruction z) {
            Label L1 = names.freshLabel();
            return List.of(
                new JumpNotZeroInstruction(safeLabel(z.lineLabel()), z.variable(), L1),
                new DecreaseInstruction(L1, z.variable()),
                new JumpNotZeroInstruction(FixedLabel.EMPTY, z.variable(), L1)
            );
        }

        if (i instanceof ConstantAssignmentInstruction c) {
            List<SInstruction> out = new ArrayList<>();
            out.addAll(oneStep(program, new ZeroVariableInstruction(safeLabel(c.lineLabel()), c.variable()), names));
            for (int k = 0; k < c.getConstant(); k++) {
                out.add(new IncreaseInstruction(FixedLabel.EMPTY, c.variable()));
            }
            return out;
        }

        if (i instanceof GotoLabelInstruction g) {
            Variable tmp = names.freshTemp();
            return List.of(
                new IncreaseInstruction(safeLabel(g.lineLabel()), tmp),
                new JumpNotZeroInstruction(FixedLabel.EMPTY, tmp, g.target())
            );
        }

        if (i instanceof JumpZeroInstruction jz) {
            Label Lskip = names.freshLabel();
            Variable tmp = names.freshTemp();
            return List.of(
                new JumpNotZeroInstruction(safeLabel(jz.lineLabel()), jz.variable(), Lskip),
                new IncreaseInstruction(FixedLabel.EMPTY, tmp),
                new JumpNotZeroInstruction(FixedLabel.EMPTY, tmp, jz.target()),
                new NeutralInstruction(Lskip, jz.variable())
            );
        }

        if (i instanceof AssignmentInstruction a) {
            Variable to = a.variable();
            Variable from = a.getFrom();
            Variable z = names.freshTemp();

            Label Lcopy = names.freshLabel();
            Label Lrestore = names.freshLabel();
            Label Lend = names.freshLabel();

            List<SInstruction> out = new ArrayList<>();
            out.add(new ZeroVariableInstruction(FixedLabel.EMPTY, to));

            out.add(new JumpZeroInstruction(FixedLabel.EMPTY, from, Lrestore));
            out.add(new DecreaseInstruction(Lcopy, from));
            out.add(new IncreaseInstruction(FixedLabel.EMPTY, to));
            out.add(new IncreaseInstruction(FixedLabel.EMPTY, z));
            out.add(new GotoLabelInstruction(FixedLabel.EMPTY, Lcopy));

            out.add(new JumpZeroInstruction(Lrestore, z, Lend));
            out.add(new DecreaseInstruction(FixedLabel.EMPTY, z));
            out.add(new IncreaseInstruction(FixedLabel.EMPTY, from));
            out.add(new GotoLabelInstruction(FixedLabel.EMPTY, Lrestore));

            out.add(new NeutralInstruction(Lend, to));
            return out;
        }

        if (i instanceof JumpEqualConstantInstruction jc) {
            Variable z = names.freshTemp();
            List<SInstruction> out = new ArrayList<>();
            out.add(new AssignmentInstruction(FixedLabel.EMPTY, z, jc.variable()));
            for (int k = 0; k < jc.getConstant(); k++) {
                out.add(new DecreaseInstruction(FixedLabel.EMPTY, z));
            }
            out.add(new JumpZeroInstruction(FixedLabel.EMPTY, z, jc.target()));
            return out;
        }

        if (i instanceof JumpEqualVariableInstruction jv) {
            Variable z1 = names.freshTemp();
            Variable z2 = names.freshTemp();
            Label L = names.freshLabel();
            Label Lcheck = names.freshLabel();
            Label Lend = names.freshLabel();

            List<SInstruction> out = new ArrayList<>();
            out.add(new AssignmentInstruction(FixedLabel.EMPTY, z1, jv.variable()));
            out.add(new AssignmentInstruction(FixedLabel.EMPTY, z2, jv.getOther()));

            out.add(new JumpZeroInstruction(L, z1, Lcheck));
            out.add(new JumpZeroInstruction(FixedLabel.EMPTY, z2, Lend));
            out.add(new DecreaseInstruction(FixedLabel.EMPTY, z1));
            out.add(new DecreaseInstruction(FixedLabel.EMPTY, z2));
            out.add(new GotoLabelInstruction(FixedLabel.EMPTY, L));

            out.add(new JumpZeroInstruction(Lcheck, z2, jv.target()));
            out.add(new NeutralInstruction(Lend, z1));
            return out;
        }

        if (i instanceof QuoteInstruction qi) {
            SProgram quoted = resolveQuotedProgram(program, qi.getFunctionName());
            List<String> args = splitArgsRespectingParens(nullToEmpty(qi.getArgsCsv()));
            int n = args.size();

            List<Variable> zIn = new ArrayList<>();
            for (int idx = 0; idx < n; idx++) zIn.add(names.freshTemp());
            Variable zy = names.freshTemp();

            List<SInstruction> out = new ArrayList<>();
            for (int idx = 0; idx < n; idx++) {
                String a = args.get(idx).trim();
                if (a.isEmpty()) continue;

                if (isFunctionCall(a)) {
                    var call = parseCall(a);
                    out.add(new QuoteInstruction(FixedLabel.EMPTY, zIn.get(idx), call.name, call.argsCsv));
                } else {
                    Variable src = Variable.ofToken(a);
                    out.add(new AssignmentInstruction(FixedLabel.EMPTY, zIn.get(idx), src));
                }
            }

            Label Lend = names.freshLabel();
            out.addAll(cloneProgramWithSubstitutions(quoted, zIn, zy, Lend, names));

            out.add(new AssignmentInstruction(Lend, qi.variable(), zy));
            return out;
        }

        if (i instanceof JumpEqualFunctionInstruction jef) {
            resolveQuotedProgram(program, jef.getFunctionName());

            Variable ztmp = names.freshTemp();
            List<SInstruction> out = new ArrayList<>();
            out.add(new QuoteInstruction(safeLabel(jef.lineLabel()),
                    ztmp, jef.getFunctionName(), jef.getArgsCsv()));
            out.add(new JumpEqualVariableInstruction(FixedLabel.EMPTY,
                    jef.variable(), ztmp, jef.target()));
            return out;
        }

        return null;
    }

    private static Label safeLabel(Label l) { return (l == null) ? FixedLabel.EMPTY : l; }

    private static SInstruction cloneWithLabel(SInstruction i, Label label) {
        if (i instanceof IncreaseInstruction inc) return new IncreaseInstruction(label, inc.variable());
        if (i instanceof DecreaseInstruction dec) return new DecreaseInstruction(label, dec.variable());
        if (i instanceof JumpNotZeroInstruction jnz) return new JumpNotZeroInstruction(label, jnz.variable(), jnz.target());
        if (i instanceof NeutralInstruction n) return new NeutralInstruction(label, n.variable());

        if (i instanceof ZeroVariableInstruction z) return new ZeroVariableInstruction(label, z.variable());
        if (i instanceof ConstantAssignmentInstruction c) return new ConstantAssignmentInstruction(label, c.variable(), c.getConstant());
        if (i instanceof GotoLabelInstruction g) return new GotoLabelInstruction(label, g.target());
        if (i instanceof JumpZeroInstruction jz) return new JumpZeroInstruction(label, jz.variable(), jz.target());
        if (i instanceof AssignmentInstruction a) return new AssignmentInstruction(label, a.variable(), a.getFrom());
        if (i instanceof JumpEqualConstantInstruction jc) return new JumpEqualConstantInstruction(label, jc.variable(), jc.getConstant(), jc.target());
        if (i instanceof JumpEqualVariableInstruction jv) return new JumpEqualVariableInstruction(label, jv.variable(), jv.getOther(), jv.target());
        if (i instanceof QuoteInstruction qi) return new QuoteInstruction(label, qi.variable(), qi.getFunctionName(), qi.getArgsCsv());
        if (i instanceof JumpEqualFunctionInstruction jef) return new JumpEqualFunctionInstruction(label, jef.variable(), jef.getFunctionName(), jef.getArgsCsv(), jef.target());
        return i;
    }

    private static List<SInstruction> cloneProgramWithSubstitutions(
            SProgram Q, List<Variable> zIn, Variable zy, Label Lend, NameGen names) {

        Map<String, Variable> vmapByToken = new HashMap<>();
        vmapByToken.put("y", zy);
        for (int i = 0; i < zIn.size(); i++) {
            vmapByToken.put("x" + (i + 1), zIn.get(i));
        }

        Map<String, Variable> zmap = new HashMap<>();
        for (SInstruction ins : Q.instructions()) {
            collectZFromInstruction(ins, zmap, names);
        }
        vmapByToken.putAll(zmap);

        Map<String, Label> lmap = new HashMap<>();
        for (SInstruction ins : Q.instructions()) {
            Label ll = ins.lineLabel();
            if (ll instanceof UserLabel ul) {
                lmap.putIfAbsent(ul.labelName(), names.freshLabel());
            }
        }

        List<SInstruction> out = new ArrayList<>();
        for (SInstruction ins : Q.instructions()) {
            out.add(copyWithSubs(ins, vmapByToken, lmap, Lend));
        }
        return out;
    }

    private static void collectZFromInstruction(SInstruction ins, Map<String, Variable> zmap, NameGen names) {
        if (ins.variable() != null && ins.variable().name().startsWith("z")) {
            zmap.computeIfAbsent(ins.variable().name(), n -> names.freshTemp());
        }
        if (ins instanceof AssignmentInstruction a) {
            if (a.getFrom() != null && a.getFrom().name().startsWith("z")) {
                zmap.computeIfAbsent(a.getFrom().name(), n -> names.freshTemp());
            }
        } else if (ins instanceof JumpEqualVariableInstruction jv) {
            if (jv.getOther() != null && jv.getOther().name().startsWith("z")) {
                zmap.computeIfAbsent(jv.getOther().name(), n -> names.freshTemp());
            }
        }
    }

    private static SInstruction copyWithSubs(SInstruction i,
                                             Map<String, Variable> vmapByToken,
                                             Map<String, Label> lmap,
                                             Label Lend) {
        Label newLabel = substLabel(i.lineLabel(), lmap);
        Variable v = substVar(i.variable(), vmapByToken);

        if (i instanceof IncreaseInstruction) {
            return new IncreaseInstruction(newLabel, v);
        }
        if (i instanceof DecreaseInstruction) {
            return new DecreaseInstruction(newLabel, v);
        }
        if (i instanceof NeutralInstruction) {
            return new NeutralInstruction(newLabel, v);
        }
        if (i instanceof JumpNotZeroInstruction jnz) {
            return new JumpNotZeroInstruction(newLabel, v, substTarget(jnz.target(), lmap, Lend));
        }
        if (i instanceof ZeroVariableInstruction) {
            return new ZeroVariableInstruction(newLabel, v);
        }
        if (i instanceof ConstantAssignmentInstruction c) {
            return new ConstantAssignmentInstruction(newLabel, v, c.getConstant());
        }
        if (i instanceof GotoLabelInstruction g) {
            return new GotoLabelInstruction(newLabel, substTarget(g.target(), lmap, Lend));
        }
        if (i instanceof JumpZeroInstruction jz) {
            return new JumpZeroInstruction(newLabel, v, substTarget(jz.target(), lmap, Lend));
        }
        if (i instanceof AssignmentInstruction a) {
            return new AssignmentInstruction(newLabel, v, substVar(a.getFrom(), vmapByToken));
        }
        if (i instanceof JumpEqualConstantInstruction jc) {
            return new JumpEqualConstantInstruction(newLabel, v, jc.getConstant(), substTarget(jc.target(), lmap, Lend));
        }
        if (i instanceof JumpEqualVariableInstruction jv) {
            return new JumpEqualVariableInstruction(newLabel, v, substVar(jv.getOther(), vmapByToken),
                    substTarget(jv.target(), lmap, Lend));
        }
        if (i instanceof QuoteInstruction qi) {
            return new QuoteInstruction(newLabel, v, qi.getFunctionName(), qi.getArgsCsv());
        }
        if (i instanceof JumpEqualFunctionInstruction jef) {
            return new JumpEqualFunctionInstruction(newLabel, v, jef.getFunctionName(), jef.getArgsCsv(),
                    substTarget(jef.target(), lmap, Lend));
        }
        return i;
    }

    private static Variable substVar(Variable in, Map<String, Variable> vmapByToken) {
        if (in == null) return null;
        Variable rep = vmapByToken.get(in.name());
        return (rep != null) ? rep : in;
    }

    private static Label substLabel(Label l, Map<String, Label> lmap) {
        if (l == null || l == FixedLabel.EMPTY || l == FixedLabel.EXIT) return l;
        if (l instanceof UserLabel ul) {
            Label rep = lmap.get(ul.labelName());
            return (rep != null) ? rep : l;
        }
        return l;
    }

    private static Label substTarget(Label target, Map<String, Label> lmap, Label Lend) {
        if (target == FixedLabel.EXIT) return Lend;
        return substLabel(target, lmap);
    }

    private static boolean isFunctionCall(String s) {
        s = s.trim();
        return s.startsWith("(") && s.endsWith(")");
    }

    private static List<String> splitArgsRespectingParens(String csv) {
        List<String> out = new ArrayList<>();
        if (csv == null || csv.isBlank()) return out;
        int depth = 0;
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < csv.length(); i++) {
            char ch = csv.charAt(i);
            if (ch == '(') { depth++; cur.append(ch); }
            else if (ch == ')') { depth--; cur.append(ch); }
            else if (ch == ',' && depth == 0) {
                out.add(cur.toString().trim());
                cur.setLength(0);
            } else {
                cur.append(ch);
            }
        }
        if (cur.length() > 0) out.add(cur.toString().trim());
        return out;
    }

    private static final Pattern CALL_P = Pattern.compile("^\\(([^,()\\s]+)(?:,(.*))?\\)$");
    private static Call parseCall(String s) {
        String t = s.trim();
        Matcher m = CALL_P.matcher(t);
        if (!m.matches()) {
            throw new IllegalArgumentException("Invalid function-call argument syntax: " + s
                    + ". Expected format: (FuncName, arg1, arg2, ...)");
        }
        String fname = m.group(1);
        String rest = m.group(2);
        if (rest == null) rest = "";
        return new Call(fname, rest.trim());
    }
    private static final class Call {
        final String name; final String argsCsv;
        Call(String n, String a){this.name=n;this.argsCsv=a;}
    }

    private static SProgram resolveQuotedProgram(SProgram host, String fname) {
        Map<String, SProgram> fmap = host.functions();
        if (fmap == null || !fmap.containsKey(fname)) {
            throw new IllegalArgumentException("QUOTE/JUMP_EQUAL_FUNCTION refers to unknown function: '" + fname + "'.");
        }
        SProgram p = fmap.get(fname);
        if (p == null) {
            throw new IllegalArgumentException("Function '" + fname + "' is null/empty in the program map.");
        }
        return p;
    }

    private static final class NameGen {
        private int nextLabel = 1;
        private int nextTemp = 1;
        NameGen(List<SInstruction> prog) {
            for (SInstruction ins : prog) {
                if (ins.lineLabel() instanceof UserLabel ul) {
                    nextLabel = Math.max(nextLabel, parseIdx(ul.labelName()) + 1);
                }
                Variable v = ins.variable();
                if (v != null) {
                    String s = v.toString();
                    if (s.startsWith("z")) nextTemp = Math.max(nextTemp, parseIdx(s) + 1);
                }

                if (ins instanceof AssignmentInstruction a) {
                    if (a.getFrom() != null) {
                        String s = a.getFrom().toString();
                        if (s.startsWith("z")) nextTemp = Math.max(nextTemp, parseIdx(s) + 1);
                    }
                } else if (ins instanceof JumpEqualVariableInstruction jv) {
                    if (jv.getOther() != null) {
                        String s = jv.getOther().toString();
                        if (s.startsWith("z")) nextTemp = Math.max(nextTemp, parseIdx(s) + 1);
                    }
                }
            }
        }
        Label freshLabel() { return new UserLabel("L" + (nextLabel++)); }
        Variable freshTemp() { return Variable.ofToken("z" + (nextTemp++)); }
        private static int parseIdx(String s) {
            try {
                String d = s.replaceAll("\\D+", "");
                return d.isEmpty() ? 0 : Integer.parseInt(d);
            } catch (Exception e) { return 0; }
        }
    }

    private static String nullToEmpty(String s) { return (s == null) ? "" : s; }
}
