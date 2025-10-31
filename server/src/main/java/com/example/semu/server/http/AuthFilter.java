package com.example.semu.server.http;

import com.example.semu.server.store.InMemoryStore;
import jakarta.servlet.*;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;

@WebFilter(filterName = "AuthFilter", urlPatterns = {"/api/*"})
public class AuthFilter implements Filter {
    @Override public void init(FilterConfig filterConfig) {}
    @Override public void destroy() {}

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        String user = null;
        if (request instanceof HttpServletRequest req) {
            user = req.getHeader("X-User");
            if (user == null || user.isBlank()) user = req.getParameter("user");
        }
        if (user == null || user.isBlank()) user = "anonymous";
        InMemoryStore.get().touchUser(user.trim());
        chain.doFilter(request, response);
    }
}
