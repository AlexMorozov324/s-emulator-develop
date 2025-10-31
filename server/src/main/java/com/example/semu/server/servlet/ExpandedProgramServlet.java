package com.example.semu.server.servlet;

import com.example.semu.server.store.ProgramStore;
import engine.execution.SimpleProgramExpander;
import engine.instruction.InstructionKind;
import engine.instruction.SInstruction;
import engine.program.SProgram;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * GET /api/programs/expanded?name=...&degree=...
 * מחזיר JSON עם degree/maxDegree ורשימת הוראות (id,type,label,text,cycles)
 * עובד גלובלית לפי שם (תוכנית ראשית או פונקציה).
 */
public class ExpandedProgramServlet extends HttpServlet {

    private final SimpleProgramExpander expander = new SimpleProgramExpander();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String name = safe(req.getParameter("name"));
        int degree = parseIntSafe(req.getParameter("degree"), 0);
        if (name.isBlank()) {
            writeErr(resp, 400, "Missing 'name' parameter");
            return;
        }

        SProgram base = ProgramStore.get().get(name);
        if (base == null) {
            writeErr(resp, 404, "Program/function '" + name + "' not found");
            return;
        }

        int maxDegree = computeMaxDegree(base);
        int d = Math.max(0, Math.min(degree, maxDegree));
        SProgram expanded = expander.expand(base, d);
        List<SInstruction> list = expanded.instructions();

        StringBuilder sb = new StringBuilder(8_192);
        sb.append("{\"name\":\"").append(esc(name)).append("\",");
        sb.append("\"degree\":").append(d).append(',');
        sb.append("\"maxDegree\":").append(maxDegree).append(',');
        sb.append("\"instructions\":[");
        for (int i = 0; i < list.size(); i++) {
            SInstruction ins = list.get(i);
            String type = (ins.kind() == InstructionKind.BASIC) ? "B" : "S";
            String label = ins.lineLabel() == null ? "" : ins.lineLabel().toString();
            String text  = ins.toString();

            if (i > 0) sb.append(',');
            sb.append('{')
              .append("\"id\":").append(i).append(',')
              .append("\"type\":\"").append(esc(type)).append("\",")
              .append("\"label\":\"").append(esc(label)).append("\",")
              .append("\"text\":\"").append(esc(text)).append("\",")
              .append("\"cycles\":").append(estimateCycles(ins))
              .append('}');
        }
        sb.append("]}");

        byte[] out = sb.toString().getBytes(StandardCharsets.UTF_8);
        resp.setStatus(200);
        resp.setContentType("application/json;charset=UTF-8");
        resp.setContentLength(out.length);
        resp.getOutputStream().write(out);
    }

    private int computeMaxDegree(SProgram base) {
        try {
            var m = SimpleProgramExpander.class.getMethod("maxSupportedDegree", SProgram.class);
            SimpleProgramExpander probe = new SimpleProgramExpander();
            Object ret = m.invoke(probe, base);
            if (ret instanceof Integer mi) return Math.max(0, mi);
        } catch (Throwable ignored) { }
        final int HARD = 15;
        int d = 0;
        SProgram cur = base;
        while (d < HARD) {
            boolean hasSynth = cur.instructions().stream().anyMatch(i -> i.kind() == InstructionKind.SYNTHETIC);
            if (!hasSynth) break;
            d++;
            cur = new SimpleProgramExpander().expand(base, d);
        }
        return d;
    }

    private static int estimateCycles(SInstruction ins) {
        // אפשר לשפר בהמשך; כרגע 1 להוראה בסיסית ו-0 לסינתטית כדי לתת אינדיקציה
        return ins.kind() == InstructionKind.BASIC ? 1 : 0;
    }

    private static void writeErr(HttpServletResponse resp, int code, String msg) throws IOException {
        String json = "{\"error\":\"" + esc(msg) + "\"}";
        byte[] b = json.getBytes(StandardCharsets.UTF_8);
        resp.setStatus(code);
        resp.setContentType("application/json;charset=UTF-8");
        resp.setContentLength(b.length);
        resp.getOutputStream().write(b);
    }

    private static String safe(String s) { return s == null ? "" : s.trim(); }
    private static int parseIntSafe(String s, int def) {
        try { return Integer.parseInt(s); } catch (Exception e) { return def; }
    }
    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\","\\\\").replace("\"","\\\"")
                .replace("<","\\u003c").replace(">","\\u003e").replace("=","\\u003d");
    }
}
