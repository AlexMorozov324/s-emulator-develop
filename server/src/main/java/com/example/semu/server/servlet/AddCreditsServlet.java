package com.example.semu.server.servlet;

import com.example.semu.server.store.InMemoryStore;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;


public class AddCreditsServlet extends HttpServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {

        String user = req.getHeader("X-User");
        if (user == null || user.isBlank()) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            writeJson(resp, "{\"ok\":false,\"error\":\"missing X-User header\"}");
            return;
        }

        String amountStr = req.getParameter("amount");
        int amount;
        try {
            amount = Integer.parseInt(amountStr == null ? "0" : amountStr.trim());
        } catch (NumberFormatException e) {
            amount = 0;
        }
        if (amount <= 0) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            writeJson(resp, "{\"ok\":false,\"error\":\"amount must be positive\"}");
            return;
        }

        InMemoryStore.get().touchUser(user); 
        int newTotal = InMemoryStore.get().addCredits(user, amount);

        resp.setStatus(HttpServletResponse.SC_OK);
        writeJson(resp, "{\"ok\":true,\"credits\":" + newTotal + "}");
    }

    private void writeJson(HttpServletResponse resp, String json) throws IOException {
        resp.setContentType("application/json; charset=UTF-8");
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resp.getOutputStream().write(json.getBytes(StandardCharsets.UTF_8));
    }
}
