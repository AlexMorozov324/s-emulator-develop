package com.example.semu.server.servlet;

import com.example.semu.server.store.InMemoryStore;
import jakarta.servlet.http.*;
import jakarta.servlet.annotation.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@WebServlet(name="ActiveUsersServlet", urlPatterns="/api/users/active")
public class ActiveUsersServlet extends HttpServlet {
    @Override protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        List<String> users = InMemoryStore.get().getActiveUsers();
        String json = toJsonArray(users);
        byte[] b = json.getBytes(StandardCharsets.UTF_8);
        resp.setContentType("application/json;charset=UTF-8");
        resp.setContentLength(b.length);
        resp.getOutputStream().write(b);
    }

    private static String toJsonArray(List<String> items) {
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (String s : items) {
            if (!first) sb.append(',');
            first = false;
            sb.append('"').append(escape(s)).append('"');
        }
        return sb.append(']').toString();
    }
    private static String escape(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
