package com.example.semu.server.servlet;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

public class ApiBypassServlet extends HttpServlet {
  @Override protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    System.out.println("ApiBypassServlet HIT: " + req.getRequestURI());
    resp.setStatus(HttpServletResponse.SC_OK);
    resp.setContentType("text/plain");
    resp.getWriter().write("api-bypass-ok");
  }

  @Override protected void doOptions(HttpServletRequest req, HttpServletResponse resp) throws IOException {

    resp.setStatus(HttpServletResponse.SC_OK);
  }
}
