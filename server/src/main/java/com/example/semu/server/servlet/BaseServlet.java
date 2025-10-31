package com.example.semu.server.servlet;

import com.example.semu.server.model.User;
import com.example.semu.server.repo.UserRegistry;
import com.google.gson.Gson;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public abstract class BaseServlet extends HttpServlet {
    protected static final Gson GSON = new Gson();

  
       protected User requireUser(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String headerUser = req.getHeader("X-User");  
        String qpUser1    = req.getParameter("user");     
        String qpUser2    = req.getParameter("x-user");  

  
        System.out.println("[Auth] X-User header = " + headerUser + 
                           " ; user qp = " + qpUser1 + 
                           " ; x-user qp = " + qpUser2);

        String name = headerUser;
        if (name == null || name.isBlank()) {
            name = (qpUser1 != null && !qpUser1.isBlank()) ? qpUser1 : qpUser2;
        }

        if (name == null || name.isBlank()) {
            resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            resp.setHeader("WWW-Authenticate", "X-User");
            resp.getOutputStream().close();
            return null;
        }
        return UserRegistry.get().getOrCreate(name.trim());
    }

    protected void json(HttpServletResponse resp, Object body) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        byte[] out = GSON.toJson(body).getBytes(StandardCharsets.UTF_8);
        resp.getOutputStream().write(out);
    }

    protected void badRequest(HttpServletResponse resp, String msg) throws IOException {
        resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        json(resp, Map.of("ok", false, "error", msg));
    }
}
