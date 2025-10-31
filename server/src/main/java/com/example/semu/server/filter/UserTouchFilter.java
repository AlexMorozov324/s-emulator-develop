package com.example.semu.server.filter;

import com.example.semu.server.store.InMemoryStore;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;

public class UserTouchFilter implements Filter {
    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (request instanceof HttpServletRequest req) {
            String user = req.getHeader("X-User");
            if (user != null && !user.isBlank()) {
                InMemoryStore.get().touchUser(user.trim());
            }
        }
        chain.doFilter(request, response);
    }
}
