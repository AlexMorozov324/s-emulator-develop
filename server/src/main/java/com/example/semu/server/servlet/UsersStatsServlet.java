package com.example.semu.server.servlet;

import com.example.semu.server.store.InMemoryStore;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.PrintWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class UsersStatsServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");

        List<InMemoryStore.UserStats> stats = InMemoryStore.get().snapshotStats();

        StringBuilder sb = new StringBuilder(256).append('[');
        for (int i = 0; i < stats.size(); i++) {
            InMemoryStore.UserStats s = stats.get(i);
            if (i > 0) sb.append(',');
            sb.append('{')
              .append("\"user\":\"").append(esc(s.user)).append("\",")
              .append("\"uploadedMain\":").append(s.uploadedMain).append(',')
              .append("\"uploadedFunctions\":").append(s.uploadedFunctions).append(',')
              .append("\"credits\":").append(s.credits).append(',')
              .append("\"runs\":").append(s.runs).append(',')
              .append("\"debugRuns\":").append(s.debugRuns)
              .append('}');
        }
        sb.append(']');

        byte[] b = sb.toString().getBytes(StandardCharsets.UTF_8);
        resp.setContentLength(b.length);
        try (PrintWriter w = resp.getWriter()) {
            w.write(sb.toString());
        }
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
