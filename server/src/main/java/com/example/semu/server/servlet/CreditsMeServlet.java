package com.example.semu.server.servlet;

import com.example.semu.server.store.InMemoryStore;
import com.google.gson.Gson;
import jakarta.servlet.http.*;
import jakarta.servlet.ServletException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public class CreditsMeServlet extends HttpServlet {
    private static final Gson GSON = new Gson();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {

        String user = req.getHeader("X-User");
        if (user == null || user.isBlank()) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }

        InMemoryStore.get().touchUser(user);
        int credits = InMemoryStore.get().getCredits(user);

        byte[] json = GSON.toJson(Map.of("user", user, "credits", credits))
                .getBytes(StandardCharsets.UTF_8);

        resp.setStatus(HttpServletResponse.SC_OK);
        resp.setContentType("application/json;charset=UTF-8");
        resp.setContentLength(json.length);
        resp.getOutputStream().write(json);
    }
}
