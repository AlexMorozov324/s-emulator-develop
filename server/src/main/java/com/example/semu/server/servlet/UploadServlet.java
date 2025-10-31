package com.example.semu.server.servlet;

import com.example.semu.server.service.ProgramUploadService;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

@MultipartConfig
public class UploadServlet extends HttpServlet {

    private final ProgramUploadService service = new ProgramUploadService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {

        resp.setContentType("application/json;charset=UTF-8");

        String user = Optional.ofNullable(req.getHeader("X-User"))
                              .filter(s -> !s.isBlank())
                              .orElse("guest");

        Part filePart = req.getPart("file");
        if (filePart == null) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            writeJson(resp, "{\"error\":\"missing form part 'file'\"}");
            return;
        }

        byte[] xmlBytes;
        try (InputStream is = filePart.getInputStream()) {
            xmlBytes = is.readAllBytes();
        }

        try {
            var result = service.handleUpload(user, new ByteArrayInputStream(xmlBytes));
            if (result.error != null) {
                resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                writeJson(resp, "{\"error\":\"" + escapeJson(result.error) + "\"}");
                return;
            }

            String programName = (result.program != null && result.program.name != null)
                    ? result.program.name
                    : "program";

            resp.setStatus(HttpServletResponse.SC_OK);
            writeJson(resp, "{\"ok\":true,\"name\":\"" + escapeJson(programName) + "\"}");
        } catch (Exception ex) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            String msg = ex.getMessage();
            if (msg == null) msg = ex.getClass().getSimpleName();
            writeJson(resp, "{\"error\":\"" + escapeJson(msg) + "\"}");
        }
    }

    private static void writeJson(HttpServletResponse resp, String json) throws IOException {
        byte[] b = json.getBytes(StandardCharsets.UTF_8);
        resp.setContentLength(b.length);
        try (PrintWriter w = resp.getWriter()) {
            w.write(json);
        }
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
