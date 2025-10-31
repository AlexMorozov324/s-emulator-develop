package com.example.semu.server.servlet;

import com.example.semu.server.model.User;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.Map;


@WebServlet(name = "CreditsServlet", urlPatterns = "/api/credits/*")
public class CreditsServlet extends BaseServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User me = requireUser(req, resp);
        if (me == null) return;

        String path = req.getPathInfo();
        if (path == null || "/me".equals(path)) {
            json(resp, Map.of(
                    "ok", true,
                    "credits", me.getCredits(),
                    "consumed", me.getConsumedCredits()
            ));
        } else {
            badRequest(resp, "Unknown GET path: " + path);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User me = requireUser(req, resp);
        if (me == null) return;

        String path = req.getPathInfo();
        if (path == null) path = "";

        if ("/charge".equals(path)) {
            String amountStr = req.getParameter("amount");
            int amount;
            try {
                amount = Integer.parseInt(amountStr);
            } catch (Exception e) {
                badRequest(resp, "amount must be integer");
                return;
            }
            if (amount <= 0) {
                badRequest(resp, "amount must be > 0");
                return;
            }
            me.addCredits(amount);
            json(resp, Map.of("ok", true, "credits", me.getCredits()));
        } else {
            badRequest(resp, "Unknown POST path: " + path);
        }
    }
}
