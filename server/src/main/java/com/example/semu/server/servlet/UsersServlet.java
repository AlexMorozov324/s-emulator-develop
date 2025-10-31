package com.example.semu.server.servlet;

import com.example.semu.server.model.User;
import com.example.semu.server.repo.UserRegistry;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;


@WebServlet(name = "UsersServlet", urlPatterns = "/api/users/active")
public class UsersServlet extends BaseServlet {

    static class UserRow {
        String name;
        int programs;
        int functions;
        int credits;
        int consumed;
        int runs;

        UserRow(User u) {
            this.name = u.getName();
            this.programs = u.getProgramsContributed();
            this.functions = u.getFunctionsContributed();
            this.credits = u.getCredits();
            this.consumed = u.getConsumedCredits();
            this.runs = u.getRunsCount();
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User me = requireUser(req, resp);
        if (me == null) return;

        List<UserRow> rows = UserRegistry.get().listActive().stream()
                .map(UserRow::new)
                .collect(Collectors.toList());
        json(resp, rows);
    }
}
