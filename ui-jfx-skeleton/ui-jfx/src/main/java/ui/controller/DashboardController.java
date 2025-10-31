package ui.controller;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.event.ActionEvent;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import ui.engine.ApiClientAdapter;
import ui.http.ApiClient;
import ui.session.Session;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class DashboardController {

    // ==== FXML ids (מתאימים ל-dashboard.fxml) ====
    @FXML private Label labelUser;
    @FXML private Label labelCredits;
    @FXML private Button btnCharge;
    @FXML private Button btnLoadFile;
    @FXML private TextField txtLoadedPath;
    @FXML private ListView<String> listUsers;
    @FXML private Button btnUnselectUser;
    @FXML private ListView<String> listPrograms;
    @FXML private Button btnExecuteProgram;
    @FXML private Button btnRefresh;

    @FXML private TableView<StatsRow> statsTable;
    @FXML private TableColumn<StatsRow,String>  colUser;
    @FXML private TableColumn<StatsRow,Number>  colUpMain;
    @FXML private TableColumn<StatsRow,Number>  colUpFns;
    @FXML private TableColumn<StatsRow,Number>  colCredits;
    @FXML private TableColumn<StatsRow,Number>  colRuns;
    @FXML private TableColumn<StatsRow,Number>  colDebugRuns;

    // ==== Infra ====
    private final ApiClientAdapter adapter = new ApiClientAdapter();
    private final HttpClient http = HttpClient.newHttpClient();

    // ==== VM לטבלת הסטטיסטיקות ====
    public static class StatsRow {
        public final String user;
        public final int uploadedMain;
        public final int uploadedFunctions;
        public final int credits;
        public final int runs;
        public final int debugRuns;

        public StatsRow(String user, int uploadedMain, int uploadedFunctions, int credits, int runs, int debugRuns) {
            this.user = user;
            this.uploadedMain = uploadedMain;
            this.uploadedFunctions = uploadedFunctions;
            this.credits = credits;
            this.runs = runs;
            this.debugRuns = debugRuns;
        }
        public String getUser() { return user; }
        public int getUploadedMain() { return uploadedMain; }
        public int getUploadedFunctions() { return uploadedFunctions; }
        public int getCredits() { return credits; }
        public int getRuns() { return runs; }
        public int getDebugRuns() { return debugRuns; }
    }

    // ==== init ====
    @FXML
    private void initialize() {
        String user = Session.getInstance().getUsername();
        if (labelUser != null) labelUser.setText("User: " + (user == null ? "-" : user));

        if (statsTable != null) {
            if (colUser != null)      colUser.setCellValueFactory(d -> new javafx.beans.property.SimpleStringProperty(d.getValue().getUser()));
            if (colUpMain != null)    colUpMain.setCellValueFactory(d -> new javafx.beans.property.SimpleIntegerProperty(d.getValue().getUploadedMain()));
            if (colUpFns != null)     colUpFns.setCellValueFactory(d -> new javafx.beans.property.SimpleIntegerProperty(d.getValue().getUploadedFunctions()));
            if (colCredits != null)   colCredits.setCellValueFactory(d -> new javafx.beans.property.SimpleIntegerProperty(d.getValue().getCredits()));
            if (colRuns != null)      colRuns.setCellValueFactory(d -> new javafx.beans.property.SimpleIntegerProperty(d.getValue().getRuns()));
            if (colDebugRuns != null) colDebugRuns.setCellValueFactory(d -> new javafx.beans.property.SimpleIntegerProperty(d.getValue().getDebugRuns()));
        }

        refreshCredits();
        refreshUsers();
        refreshPrograms();
        refreshStats();
    }

    // ==== Actions ====
    @FXML
    private void onLoadFile() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Upload S-Emulator program (XML)");
        fc.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("XML files", "*.xml"),
                new FileChooser.ExtensionFilter("All files", "*.*")
        );
        File f = fc.showOpenDialog(getWindow());
        if (f == null) return;

        try {
            adapter.uploadProgram(f.toPath());
            if (txtLoadedPath != null) txtLoadedPath.setText(f.getAbsolutePath());
            refreshPrograms();
            refreshStats();
            showInfo("Upload", "File uploaded successfully.");
        } catch (Exception ex) {
            showError("Upload failed", ex);
        }
    }

    @FXML
    private void onUnselectUser() {
        if (listUsers != null) listUsers.getSelectionModel().clearSelection();
    }

    @FXML
    private void onExecuteProgram() {
        String selected = (listPrograms == null) ? null : listPrograms.getSelectionModel().getSelectedItem();
        if (selected == null || selected.isBlank()) {
            showWarn("Please select a program to execute.");
            return;
        }
        adapter.setSelectedProgramByName(selected);
        try {
            Stage stage = (Stage) labelUser.getScene().getWindow();
            Parent root = FXMLLoader.load(getClass().getResource("/ui/main.fxml"));
            stage.setScene(new Scene(root, 1200, 800));
            stage.setTitle("S-Emulator – Execution (" + selected + ")");
            stage.show();
        } catch (Exception ex) {
            showError("Open Execution screen failed", ex);
        }
    }

    @FXML
    private void onRefresh() {
        refreshCredits();
        refreshUsers();
        refreshPrograms();
        refreshStats();
    }

    @FXML private void onCharge() { onChargeImpl(); }
    @FXML private void onCharge(ActionEvent e) { onChargeImpl(); }

    private void onChargeImpl() {
        TextInputDialog dlg = new TextInputDialog("50");
        dlg.setTitle("Charge Credits");
        dlg.setHeaderText("Enter amount of credits to add");
        dlg.setContentText("Amount:");
        dlg.showAndWait().ifPresent(amount -> {
            try {
                int amt = Integer.parseInt(amount.trim());
                if (amt <= 0) return;
                String form = "amount=" + amt;
                HttpRequest req = HttpRequest.newBuilder(URI.create(apiBase() + "/api/credits/add"))
                        .header("Authorization", bearer())
                        .header("X-User", currentUserOrEmpty())
                        .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                        .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
                        .build();
                HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (resp.statusCode() >= 400) throw new RuntimeException("HTTP " + resp.statusCode());
                int c = parseInt(resp.body(), "credits", 0);
                if (labelCredits != null) labelCredits.setText(Integer.toString(c));
            } catch (Exception ex) {
                showError("Charge credits failed", ex);
            }
        });
    }

    // ==== Data fetchers ====
    private void refreshPrograms() {
        try {
            List<String> items = adapter.listSelectablePrograms();
            if (listPrograms != null) {
                listPrograms.setItems(FXCollections.observableArrayList(items));
                if (!items.isEmpty()) {
                    String current = adapter.getSelectedProgramName();
                    if (current != null && items.contains(current)) {
                        listPrograms.getSelectionModel().select(current);
                    } else {
                        listPrograms.getSelectionModel().select(0);
                    }
                } else {
                    listPrograms.setItems(FXCollections.observableArrayList());
                }
            }
        } catch (RuntimeException ex) {
            showError("Fetch programs failed", ex);
            if (listPrograms != null) listPrograms.setItems(FXCollections.observableArrayList());
        }
    }

    private void refreshUsers() {
        try {
            String url = apiBase() + "/api/users/active";
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .header("Authorization", bearer())
                    .header("X-User", currentUserOrEmpty())
                    .GET().build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() >= 400) throw new RuntimeException("HTTP " + resp.statusCode());
            List<String> users = parseStringArray(resp.body());
            if (listUsers != null) listUsers.setItems(FXCollections.observableArrayList(users));
        } catch (Exception ex) {
            showError("Fetch active users failed", ex);
            if (listUsers != null) listUsers.setItems(FXCollections.observableArrayList());
        }
    }

    private void refreshCredits() {
        try {
            String url = apiBase() + "/api/credits/me";
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .header("Authorization", bearer())
                    .header("X-User", currentUserOrEmpty())
                    .GET().build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() >= 400) throw new RuntimeException("HTTP " + resp.statusCode());
            int credits = parseInt(resp.body(), "credits", 0);
            if (labelCredits != null) labelCredits.setText(Integer.toString(credits));
        } catch (Exception ex) {
            if (labelCredits != null) labelCredits.setText("-");
        }
    }

    private void refreshStats() {
        if (statsTable == null) return;
        try {
            String url = apiBase() + "/api/users/stats";
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .header("Authorization", bearer())
                    .header("X-User", currentUserOrEmpty())
                    .GET().build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() >= 400) throw new RuntimeException("HTTP " + resp.statusCode());
            List<StatsRow> rows = parseStats(resp.body());
            statsTable.setItems(FXCollections.observableArrayList(rows));
        } catch (Exception ex) {
            showError("Fetch users stats failed", ex);
            statsTable.setItems(FXCollections.observableArrayList());
        }
    }

    // ==== JSON helpers (מינימליים) ====
    private static List<String> parseStringArray(String json) {
        if (json == null || !json.trim().startsWith("[")) return List.of();
        List<String> out = new ArrayList<>();
        int i = 0;
        while (i < json.length()) {
            int q1 = json.indexOf('"', i);
            if (q1 < 0) break;
            int q2 = json.indexOf('"', q1 + 1);
            if (q2 < 0) break;
            out.add(json.substring(q1 + 1, q2));
            i = q2 + 1;
        }
        return out;
    }

    private static List<StatsRow> parseStats(String json) {
        List<StatsRow> out = new ArrayList<>();
        if (json == null || !json.trim().startsWith("[")) return out;
        int i = 0, n = json.length();
        while (i < n) {
            int objStart = json.indexOf('{', i);
            if (objStart < 0) break;
            int depth = 0, j = objStart;
            boolean str = false;
            for (; j < n; j++) {
                char c = json.charAt(j);
                if (c == '"' && (j == 0 || json.charAt(j - 1) != '\\')) str = !str;
                if (str) continue;
                if (c == '{') depth++;
                else if (c == '}') { depth--; if (depth == 0) break; }
            }
            if (j >= n) break;
            String obj = json.substring(objStart, j + 1);
            out.add(new StatsRow(
                    parseStr(obj, "user"),
                    parseInt(obj, "uploadedMain", 0),
                    parseInt(obj, "uploadedFunctions", 0),
                    parseInt(obj, "credits", 0),
                    parseInt(obj, "runs", 0),
                    parseInt(obj, "debugRuns", 0)
            ));
            i = j + 1;
        }
        return out;
    }

    private static String parseStr(String json, String field) {
        String key = "\"" + field + "\"";
        int p = json.indexOf(key); if (p < 0) return "";
        int colon = json.indexOf(':', p + key.length()); if (colon < 0) return "";
        int q1 = json.indexOf('"', colon + 1); if (q1 < 0) return "";
        int q2 = json.indexOf('"', q1 + 1); if (q2 < 0) return "";
        return json.substring(q1 + 1, q2);
    }

    private static int parseInt(String json, String field, int def) {
        String key = "\"" + field + "\"";
        int p = json.indexOf(key); if (p < 0) return def;
        int colon = json.indexOf(':', p + key.length()); if (colon < 0) return def;
        int i = colon + 1;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
        int j = i;
        while (j < json.length()) {
            char c = json.charAt(j);
            if (c == ',' || c == '}' || c == ']') break;
            j++;
        }
        try { return Integer.parseInt(json.substring(i, j).trim()); }
        catch (Exception e) { return def; }
    }

    // ==== Utils ====
    private Stage getWindow() {
        return (Stage) (labelUser != null && labelUser.getScene() != null ? labelUser.getScene().getWindow() : null);
    }

    private void showError(String title, Throwable ex) {
        Platform.runLater(() -> {
            Alert a = new Alert(Alert.AlertType.ERROR);
            a.setTitle("Error");
            a.setHeaderText(title);
            a.setContentText(ex == null ? "" : String.valueOf(ex.getMessage()));
            a.showAndWait();
        });
    }
    private void showInfo(String title, String msg) {
        Platform.runLater(() -> {
            Alert a = new Alert(Alert.AlertType.INFORMATION);
            a.setTitle(title);
            a.setHeaderText(null);
            a.setContentText(msg);
            a.showAndWait();
        });
    }
    private void showWarn(String msg) {
        Platform.runLater(() -> {
            Alert a = new Alert(Alert.AlertType.WARNING);
            a.setTitle("Warning");
            a.setHeaderText(null);
            a.setContentText(msg);
            a.showAndWait();
        });
    }

    // ==== Helpers for base/token/username ====
    private static String apiBase() {
        try {
            var f = ApiClient.class.getDeclaredField("baseUrl");
            f.setAccessible(true);
            return (String) f.get(ApiClient.get());
        } catch (Exception e) {
            throw new IllegalStateException("ApiClient baseUrl not accessible. Ensure ApiClient.init(base) was called.", e);
        }
    }

    private static String bearer() {
        try {
            var f = ApiClient.class.getDeclaredField("token");
            f.setAccessible(true);
            var t = (String) f.get(ApiClient.get());
            return (t == null || t.isBlank()) ? "" : ("Bearer " + t);
        } catch (Exception e) {
            return "";
        }
    }

    private static String currentUserOrEmpty() {
        try {
            var cls = Class.forName("ui.session.Session");
            var get = cls.getMethod("getInstance"); Object inst = get.invoke(null);
            var m = cls.getMethod("getUsername"); Object u = m.invoke(inst);
            return u == null ? "" : u.toString();
        } catch (Throwable t) { return ""; }
    }
}
