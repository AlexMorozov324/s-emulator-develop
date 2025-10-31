package ui.engine;

import ui.MainController.HistoryVM;
import ui.MainController.InstructionVM;
import ui.http.ApiClient;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class ApiClientAdapter implements EngineAdapter {

    // ======= Records =======
    public static record ExpandedProgram(int degree, int maxDegree, List<InstructionVM> instructions) {}

    public static record ExecuteResult(
            boolean ok,
            String program,
            String mode,
            int cycles,
            int creditsLeft,
            String error,
            int y,
            String inputsEcho,
            Map<String,Integer> vars
    ) {}

    // ======= HTTP =======
    private final java.net.http.HttpClient http = java.net.http.HttpClient.newHttpClient();

    // ======= State (to emulate RealEngineAdapter UX) =======
    private String selectedProgramName = "(main)";
    private int curDegree = 0;
    private int maxDegree = 0;
    private int cycles = 0;

    private List<InstructionVM> lastProgram = Collections.emptyList();
    private final Map<String,Integer> lastVars = new LinkedHashMap<>();
    private final Map<String, List<HistoryVM>> historyByProgram = new LinkedHashMap<>();

    // ======= Public helpers used by UI =======

    public String getSelectedProgramName() {
        return (selectedProgramName == null || selectedProgramName.isBlank()) ? "(main)" : selectedProgramName;
    }

    public List<String> listSelectablePrograms() {
        try {
            var req = newGet("/api/programs/list").build();
            var resp = http.send(req, java.net.http.HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() >= 400)
                throw new RuntimeException("listSelectablePrograms failed: HTTP " + resp.statusCode());
            return parseJsonStringArray(resp.body());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }

    public void setSelectedProgramByName(String name) {
        this.selectedProgramName = (name == null || name.isBlank()) ? "(main)" : name.trim();
        this.curDegree = 0; 
    }

    // ======= Expand (server) =======

    public ExpandedProgram fetchExpanded(String programName, int degree) {
        if (programName == null || programName.isBlank()) programName = getSelectedProgramName();
        String qName   = urlEnc(programName);
        String qDegree = Integer.toString(Math.max(0, degree));
        try {
            String url = "/api/programs/expanded?name=" + qName + "&degree=" + qDegree;
            var req = newGet(url).build();
            var resp = http.send(req, java.net.http.HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() >= 400)
                throw new RuntimeException("fetchExpanded failed: HTTP " + resp.statusCode());

            var parsed = parseExpanded(resp.body());
            this.selectedProgramName = programName;
            this.curDegree = Math.max(0, parsed.degree());
            this.maxDegree = Math.max(0, parsed.maxDegree());
            this.lastProgram = parsed.instructions() == null ? Collections.emptyList() : parsed.instructions();

            // reset vars snapshot for new expansion
            lastVars.clear();

            return parsed;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }

    // ======= Execute (server) =======

    public ExecuteResult executeProgram(String mode, String inputsCsv) {
        String name = getSelectedProgramName();
        String form = "name=" + urlEnc(name)
                + "&mode=" + urlEnc(mode == null ? "run" : mode)
                + "&inputs=" + urlEnc(inputsCsv == null ? "" : inputsCsv);
        try {
            var req = java.net.http.HttpRequest.newBuilder(URI.create(apiBase() + "/api/programs/execute"))
                    .header("Authorization", bearer())
                    .header("X-User", currentUserOrEmpty())
                    .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                    .POST(java.net.http.HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
                    .build();
            var resp = http.send(req, java.net.http.HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            String body = resp.body();
            if (resp.statusCode() >= 400) {
                return new ExecuteResult(false, name, mode, 0, 0,
                        "HTTP " + resp.statusCode() + ": " + body, 0, null, Map.of());
            }

            boolean ok       = parseJsonFieldBoolean(body, "ok", false);
            int cyc          = parseJsonFieldInt(body, "cycles", 0);
            int left         = parseJsonFieldInt(body, "creditsLeft", 0);
            String pr        = Optional.ofNullable(parseJsonFieldString(body, "program")).orElse(name);
            String md        = Optional.ofNullable(parseJsonFieldString(body, "mode")).orElse(mode);
            int y            = parseJsonFieldInt(body, "y", 0);
            String inputsEcho= parseJsonFieldString(body, "inputsEcho");
            Map<String,Integer> vars = parseJsonMapInt(body, "vars");

            this.cycles = cyc;
            lastVars.clear();
            lastVars.putAll(vars == null ? Map.of() : vars);

            // היסטוריה מקומית לפי תוכנית
            String ctx = getSelectedProgramName();
            List<HistoryVM> list = historyByProgram.computeIfAbsent(ctx, k -> new ArrayList<>());
            int runId = list.size() + 1;
            list.add(new HistoryVM(
                    runId,
                    curDegree + " / " + maxDegree,
                    (inputsEcho == null || inputsEcho.isBlank()) ? (inputsCsv == null ? "" : inputsCsv) : inputsEcho,
                    y,
                    cyc,
                    new LinkedHashMap<>(lastVars)
            ));

            return new ExecuteResult(ok, pr, md, cyc, left, ok ? null : body, y, inputsEcho, vars);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }

    public ExecuteResult executeProgram(String mode) { return executeProgram(mode, ""); }

    // ======= EngineAdapter implementation =======

    @Override
    public void loadProgram(Path xmlPath) {
        try {
            uploadProgram(xmlPath);
            fetchExpanded(getSelectedProgramName(), 0);
        } catch (Exception e) {
            throw new RuntimeException("Upload failed: " + e.getMessage(), e);
        }
    }

    @Override public String getProgramName() { return getSelectedProgramName(); }
    @Override public int getMaxDegree()     { return maxDegree; }
    @Override public int getCurrentDegree() { return curDegree; }

    @Override
    public void expandToDegree(int degree) {
        ExpandedProgram ep = fetchExpanded(getSelectedProgramName(), Math.max(0, degree));
        this.curDegree = ep.degree();
        this.maxDegree = ep.maxDegree();
        this.lastProgram = ep.instructions();
    }

    @Override public void expandMinus() { expandToDegree(curDegree - 1); }
    @Override public void expandPlus()  { expandToDegree(curDegree + 1); }

    @Override
    public List<InstructionVM> getCurrentProgram() {
        return (lastProgram == null) ? Collections.emptyList() : lastProgram;
    }

    @Override
    public void runOnce(String commaSeparatedInputs) {
        ExecuteResult r = executeProgram("run", commaSeparatedInputs == null ? "" : commaSeparatedInputs);
        if (!r.ok) throw new RuntimeException(r.error == null ? "Run failed" : r.error);
        this.cycles = r.cycles;
    }

    @Override public int getCycles() { return cycles; }

    @Override
    public Map<String, Integer> getVariables() {
        return new LinkedHashMap<>(lastVars);
    }

    @Override public void debugStart()  { executeProgram("debug", ""); }
    @Override public void debugStep()   { /* optional – server-side */ }
    @Override public void debugStop()   { /* optional – server-side */ }
    @Override public void debugResume() { /* optional – server-side */ }

    @Override
    public List<HistoryVM> getHistory() {
        String ctx = getSelectedProgramName();
        List<HistoryVM> list = historyByProgram.get(ctx);
        return (list == null) ? List.of() : new ArrayList<>(list);
    }

    @Override
    public List<InstructionVM> lineageOfRow(int rowIndex) {
        // אם בעתיד יהיה endpoint ל-lineage – נממש כאן. כרגע נחזיר ריק.
        return List.of();
    }

    // ======= Upload =======

    public void uploadProgram(Path xmlFile) throws Exception {
        if (xmlFile == null || !Files.exists(xmlFile))
            throw new IllegalArgumentException("File not found: " + xmlFile);
        String boundary = "----SemuBoundary" + UUID.randomUUID();
        byte[] body = buildMultipartBody(boundary, xmlFile);
        String path = "/api/programs/upload";

        var request = java.net.http.HttpRequest.newBuilder(URI.create(apiBase() + path))
                .header("Authorization", bearer())
                .header("X-User", currentUserOrEmpty())
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(java.net.http.HttpRequest.BodyPublishers.ofByteArray(body))
                .build();

        var resp = http.send(request, java.net.http.HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() >= 400)
            throw new RuntimeException("Upload HTTP " + resp.statusCode() + ": " + resp.body());
        String name = parseJsonFieldString(resp.body(), "name");
        if (name != null && !name.isBlank()) setSelectedProgramByName(name);
    }

    private byte[] buildMultipartBody(String boundary, Path file) throws IOException {
        String fileName = file.getFileName().toString();
        byte[] fileBytes = Files.readAllBytes(file);
        String part1 = "--" + boundary + "\r\n" +
                "Content-Disposition: form-data; name=\"file\"; filename=\"" + fileName + "\"\r\n" +
                "Content-Type: application/xml\r\n\r\n";
        String part2 = "\r\n--" + boundary + "--\r\n";
        byte[] p1 = part1.getBytes(StandardCharsets.UTF_8);
        byte[] p2 = part2.getBytes(StandardCharsets.UTF_8);
        byte[] all = new byte[p1.length + fileBytes.length + p2.length];
        System.arraycopy(p1, 0, all, 0, p1.length);
        System.arraycopy(fileBytes, 0, all, p1.length, fileBytes.length);
        System.arraycopy(p2, 0, all, p1.length + fileBytes.length, p2.length);
        return all;
    }

    // ======= JSON mini =======

    private static List<String> parseJsonStringArray(String json) {
        if (json == null) return List.of();
        json = json.trim();
        if (!json.startsWith("[")) return List.of();
        List<String> out = new ArrayList<>();
        int i = 0, n = json.length();
        while (i < n) {
            char c = json.charAt(i);
            if (c == '"') {
                int j = i + 1; StringBuilder sb = new StringBuilder();
                while (j < n) {
                    char cj = json.charAt(j);
                    if (cj == '\\') {
                        if (j + 1 < n) { sb.append(json.charAt(j + 1)); j += 2; } else j++;
                    } else if (cj == '"') break;
                    else { sb.append(cj); j++; }
                }
                out.add(sb.toString());
                i = j + 1;
            } else i++;
        }
        return out;
    }

    private static String parseJsonFieldString(String json, String field) {
        if (json == null || field == null) return null;
        String key = "\"" + field + "\"";
        int p = json.indexOf(key); if (p < 0) return null;
        int colon = json.indexOf(':', p + key.length()); if (colon < 0) return null;
        int q1 = json.indexOf('"', colon + 1); if (q1 < 0) return null;
        int q2 = json.indexOf('"', q1 + 1); if (q2 < 0) return null;
        return json.substring(q1 + 1, q2);
    }

    private static boolean parseJsonFieldBoolean(String json, String field, boolean def) {
        if (json == null || field == null) return def;
        String key = "\"" + field + "\"";
        int p = json.indexOf(key); if (p < 0) return def;
        int colon = json.indexOf(':', p + key.length()); if (colon < 0) return def;
        int i = colon + 1; while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
        if (json.regionMatches(true, i, "true", 0, 4))  return true;
        if (json.regionMatches(true, i, "false", 0, 5)) return false;
        return def;
    }

    private static int parseJsonFieldInt(String json, String field, int def) {
        if (json == null || field == null) return def;
        String key = "\"" + field + "\"";
        int p = json.indexOf(key); if (p < 0) return def;
        int colon = json.indexOf(':', p + key.length()); if (colon < 0) return def;
        int i = colon + 1; while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
        int j = i; while (j < json.length()) {
            char c = json.charAt(j);
            if (c == ',' || c == '}' || c == ']') break;
            j++;
        }
        try { return Integer.parseInt(json.substring(i, j).trim()); }
        catch (Exception e) { return def; }
    }

    private static ExpandedProgram parseExpanded(String json) {
        int degree = parseJsonFieldInt(json, "degree", 0);
        int maxDeg = parseJsonFieldInt(json, "maxDegree", 0);
        List<InstructionVM> ins = parseInstructionsArray(json);
        return new ExpandedProgram(degree, maxDeg, ins);
    }

    private static List<InstructionVM> parseInstructionsArray(String json) {
        List<InstructionVM> out = new ArrayList<>();
        if (json == null) return out;
        String key = "\"instructions\"";
        int p = json.indexOf(key); if (p < 0) return out;
        int arrStart = json.indexOf('[', p + key.length()); if (arrStart < 0) return out;
        int arrEnd = findMatching(json, arrStart, '[', ']'); if (arrEnd < 0) return out;
        String arr = json.substring(arrStart + 1, arrEnd).trim();
        int i = 0;
        while (i < arr.length()) {
            int objStart = arr.indexOf('{', i); if (objStart < 0) break;
            int objEnd = findMatching(arr, objStart, '{', '}'); if (objEnd < 0) break;
            String obj = arr.substring(objStart, objEnd + 1);
            out.add(parseOneInstruction(obj));
            i = objEnd + 1;
        }
        return out;
    }

    private static String prettify(String text) {
        if (text == null) return "";
        String t = text.replace("\\u003c","<").replace("\\u003e",">").replace("\\u003d","=");
        int at = t.indexOf('@');
        if (at > 0) t = t.substring(0, at);
        if (t.startsWith("engine.")) {
            int dot = t.lastIndexOf('.');
            return (dot >= 0 ? t.substring(dot + 1) : t);
        }
        return t;
    }

    private static InstructionVM parseOneInstruction(String obj) {
        int id      = parseJsonFieldInt(obj, "id", 0);
        int cycles  = parseJsonFieldInt(obj, "cycles", 0);
        String type = parseJsonFieldString(obj, "type");
        String label= parseJsonFieldString(obj, "label");
        String text = prettify(parseJsonFieldString(obj, "text"));
        return new InstructionVM(id, nullToEmpty(type), nullToEmpty(label), nullToEmpty(text), cycles);
    }

    private static int findMatching(String s, int openPos, char open, char close) {
        int depth = 0; boolean inString = false;
        for (int i = openPos; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' && (i == 0 || s.charAt(i - 1) != '\\')) inString = !inString;
            if (inString) continue;
            if (c == open) depth++;
            else if (c == close) { depth--; if (depth == 0) return i; }
        }
        return -1;
    }

    private static Map<String,Integer> parseJsonMapInt(String json, String field) {
        Map<String,Integer> out = new LinkedHashMap<>();
        if (json == null || field == null) return out;
        String key = "\"" + field + "\"";
        int p = json.indexOf(key); if (p < 0) return out;
        int brace = json.indexOf('{', p + key.length()); if (brace < 0) return out;
        int end = findMatching(json, brace, '{', '}'); if (end < 0) return out;
        String obj = json.substring(brace + 1, end);
        int i = 0;
        while (i < obj.length()) {
            int k1 = obj.indexOf('"', i); if (k1 < 0) break;
            int k2 = obj.indexOf('"', k1 + 1); if (k2 < 0) break;
            String k = obj.substring(k1 + 1, k2);
            int colon = obj.indexOf(':', k2 + 1); if (colon < 0) break;
            int j = colon + 1;
            while (j < obj.length() && Character.isWhitespace(obj.charAt(j))) j++;
            int j2 = j;
            while (j2 < obj.length() && obj.charAt(j2) != ',' && obj.charAt(j2) != '}') j2++;
            try { out.put(k, Integer.parseInt(obj.substring(j, j2).trim())); } catch (Exception ignored) {}
            i = j2 + 1;
        }
        return out;
    }

    private static String nullToEmpty(String s) { return s == null ? "" : s; }

    // ======= HTTP helpers (baseUrl, bearer, X-User) =======

    private java.net.http.HttpRequest.Builder newGet(String pathOrQuery) {
        String url = pathOrQuery.startsWith("http") ? pathOrQuery
                : apiBase() + (pathOrQuery.startsWith("/") ? pathOrQuery : ("/" + pathOrQuery));
        return java.net.http.HttpRequest.newBuilder(URI.create(url))
                .header("Authorization", bearer())
                .header("X-User", currentUserOrEmpty())
                .GET();
    }

    private static String urlEnc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }

    private static String currentUserOrEmpty() {
        try {
            var cls = Class.forName("ui.session.Session");
            var get = cls.getMethod("getInstance"); Object inst = get.invoke(null);
            var m = cls.getMethod("getUsername"); Object u = m.invoke(inst);
            return u == null ? "" : u.toString();
        } catch (Throwable t) { return ""; }
    }

    private static String apiBase() {
        try {
            var f = ApiClient.class.getDeclaredField("baseUrl");
            f.setAccessible(true); return (String) f.get(ApiClient.get());
        } catch (Exception e) {
            throw new IllegalStateException("ApiClient baseUrl not accessible. Ensure ApiClient.init(base) was called.", e);
        }
    }

    private static String bearer() {
        try {
            var f = ApiClient.class.getDeclaredField("token");
            f.setAccessible(true); var t = (String) f.get(ApiClient.get());
            return (t == null || t.isBlank()) ? "" : ("Bearer " + t);
        } catch (Exception e) { return ""; }
    }
}
