package com.example.semu.server.http;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

public abstract class BaseServlet extends HttpServlet {

    // ---------- HTTP / JSON ----------

    protected void writeJson(HttpServletResponse resp, int status, String json) throws IOException {
        resp.setStatus(status);
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resp.setContentType("application/json;charset=UTF-8");
        resp.getWriter().write(json == null ? "" : json);
    }

    protected static String jsonError(String message) {
        return "{\"ok\":false,\"error\":\"" + escape(message == null ? "" : message) + "\"}";
    }

    protected static String toJsonArrayOfStrings(List<String> items) {
        if (items == null || items.isEmpty()) return "[]";
        StringBuilder sb = new StringBuilder(items.size() * 8);
        sb.append('[');
        boolean first = true;
        for (String s : items) {
            if (!first) sb.append(',');
            first = false;
            sb.append('"').append(escape(s)).append('"');
        }
        sb.append(']');
        return sb.toString();
    }

    // ---------- Request helpers ----------

    protected static String param(HttpServletRequest req, String name, String defVal) {
        String v = req.getParameter(name);
        return (v == null || v.trim().isEmpty()) ? defVal : v.trim();
    }

    protected static int parseInt(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    protected static long parseLong(String s, long def) {
        try { return Long.parseLong(s.trim()); } catch (Exception e) { return def; }
    }

    protected static String safe(String s) {
        return s == null ? "" : s.trim();
    }

    // ---------- JSON building helpers (kv) ----------

    protected static StringBuilder kv(StringBuilder sb, String key, String value) {
        sb.append('"').append(escape(key)).append('"')
          .append(':')
          .append('"').append(escape(value == null ? "" : value)).append('"');
        return sb;
    }

    protected static StringBuilder kv(StringBuilder sb, String key, boolean value) {
        sb.append('"').append(escape(key)).append('"')
          .append(':')
          .append(value ? "true" : "false");
        return sb;
    }

    protected static StringBuilder kv(StringBuilder sb, String key, Number value) {
        sb.append('"').append(escape(key)).append('"')
          .append(':')
          .append(value == null ? "0" : value.toString());
        return sb;
    }

    // ---------- Minimal JSON string escaper ----------
    protected static String escape(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(Math.max(16, s.length()));
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"'  -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) out.append(String.format("\\u%04x", (int) c));
                    else out.append(c);
                }
            }
        }
        return out.toString();
    }
}
