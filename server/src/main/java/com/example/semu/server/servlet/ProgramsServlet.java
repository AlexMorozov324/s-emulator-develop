package com.example.semu.server.servlet;

import com.example.semu.server.store.InMemoryStore;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;


public class ProgramsServlet extends HttpServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {

        String user = req.getHeader("X-User");
        if (user == null || user.isBlank()) {
            writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "missing X-User header");
            return;
        }

        String name = strOr(req.getParameter("name"), "(main)");
        String mode = strOr(req.getParameter("mode"), "run");
        String inputsCsv = strOr(req.getParameter("inputs"), "").trim();

        // פרס הקלטים כמספרים
        List<Integer> inputs = parseCsvInts(inputsCsv);

        int base = "debug".equalsIgnoreCase(mode) ? 2 : 1;
        int nonZero = (int) inputs.stream().filter(v -> v != 0).count();
        int usedCycles = Math.max(1, base + nonZero);

        int y = inputs.stream().mapToInt(Integer::intValue).sum();

        // ניכוי קרדיטים, רישום הרצה
        InMemoryStore.get().deductCredits(user, usedCycles);
        InMemoryStore.get().recordRun(user, "debug".equalsIgnoreCase(mode));
        int left = InMemoryStore.get().getCredits(user);

        String json = "{"
                + "\"ok\":true"
                + ",\"program\":\"" + esc(name) + "\""
                + ",\"mode\":\"" + esc(mode) + "\""
                + ",\"cycles\":" + usedCycles
                + ",\"creditsLeft\":" + left
                + ",\"inputsEcho\":\"" + esc(inputsCsv) + "\""
                + ",\"y\":" + y
                + "}";

        writeJson(resp, HttpServletResponse.SC_OK, json);
    }

    // ===== Utilities =====

    private static List<Integer> parseCsvInts(String csv) {
        List<Integer> out = new ArrayList<>();
        if (csv == null || csv.isBlank()) return out;
        String[] parts = csv.split(",");
        for (String p : parts) {
            String s = p.trim();
            if (s.isEmpty()) continue;
            try {
                out.add(Integer.parseInt(s));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    private static String strOr(String s, String def) {
        return (s == null || s.isBlank()) ? def : s;
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private void writeJson(HttpServletResponse resp, int status, String json) throws IOException {
        resp.setStatus(status);
        resp.setContentType("application/json; charset=UTF-8");
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resp.getOutputStream().write(json.getBytes(StandardCharsets.UTF_8));
    }

    private void writeError(HttpServletResponse resp, int status, String message) throws IOException {
        String json = "{\"ok\":false,\"error\":\"" + esc(message) + "\"}";
        writeJson(resp, status, json);
    }
}
