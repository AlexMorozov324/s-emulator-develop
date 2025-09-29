package ui;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.HBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import ui.engine.EngineAdapter;
import ui.engine.RealEngineAdapter;

import java.io.File;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class MainController {

    // ====== View Models ======
    public static class InstructionVM {
        private final int id;
        private final String type;
        private final String label;
        private final String text;
        private final int cycles;

        public InstructionVM(int id, String type, String label, String text, int cycles) {
            this.id = id; this.type = type; this.label = label; this.text = text; this.cycles = cycles;
        }
        public int getId() { return id; }
        public String getType() { return type; }
        public String getLabel() { return label; }
        public String getText() { return text; }
        public int getCycles() { return cycles; }
    }

    public static class HistoryVM {
        private final int runId;
        private final String degree;
        private final String inputsCsv;
        private final int y;
        private final int cycles;
        private final Map<String,Integer> varsSnapshot;

        public HistoryVM(int runId,
                         String degree,
                         String inputsCsv,
                         int y,
                         int cycles,
                         Map<String,Integer> varsSnapshot) {
            this.runId = runId; this.degree = degree; this.inputsCsv = inputsCsv; this.y = y; this.cycles = cycles;
            this.varsSnapshot = (varsSnapshot == null) ? Map.of() : varsSnapshot;
        }

        public int getRunId() { return runId; }
        public String getDegree() { return degree; }
        public String getInputsCsv() { return inputsCsv; }
        public int getY() { return y; }
        public int getCycles() { return cycles; }
        public Map<String,Integer> getVarsSnapshot() { return varsSnapshot; }
    }

    public static class VarRow {
        private final String name; private final int value;
        public VarRow(String name, int value) { this.name = name; this.value = value; }
        public String getName() { return name; }
        public int getValue() { return value; }
    }

    // ====== FXML refs ======
    @FXML private Label lblProgramName;
    @FXML private Label lblDegree;
    @FXML private Label lblCycles;

    @FXML private HBox boxInputs;
    @FXML private TextField inputX1;
    @FXML private TextField inputX2;
    @FXML private TextField txtHighlight;

    @FXML private Label lblSummary;

    @FXML private Button btnExpandMinus, btnExpandPlus, btnRun, btnDebugStart, btnStep, btnStop, btnResume;
    @FXML private Button btnShow, btnReRun;
    @FXML private Button btnNewRun;

    @FXML private TableView<InstructionVM> tblProgram;
    @FXML private TableColumn<InstructionVM, Number> colId;
    @FXML private TableColumn<InstructionVM, String>  colType;
    @FXML private TableColumn<InstructionVM, String>  colLabel;
    @FXML private TableColumn<InstructionVM, String>  colText;
    @FXML private TableColumn<InstructionVM, Number> colCycles;

    @FXML private TableView<InstructionVM> tblHistoryChain;
    @FXML private TableColumn<InstructionVM, Number> colHCId;
    @FXML private TableColumn<InstructionVM, String>  colHCType;
    @FXML private TableColumn<InstructionVM, String>  colHCLabel;
    @FXML private TableColumn<InstructionVM, String>  colHCText;

    @FXML private TableView<HistoryVM> tblHistory;
    @FXML private TableColumn<HistoryVM, Number> colRunId;
    @FXML private TableColumn<HistoryVM, String>  colRunDegree;
    @FXML private TableColumn<HistoryVM, String>  colRunInputs;
    @FXML private TableColumn<HistoryVM, Number> colRunY;
    @FXML private TableColumn<HistoryVM, Number> colRunCycles;

    @FXML private TableView<VarRow> tblVars;
    @FXML private TableColumn<VarRow, String>  colVarName;
    @FXML private TableColumn<VarRow, Number> colVarValue;

    @FXML private ComboBox<String> comboFunction;

    @FXML private ProgressBar progressBar;

    private final EngineAdapter engine = new RealEngineAdapter();

    // ====== State for dynamic inputs & changed-vars highlighting ======
    private final Map<String, TextField> dynamicInputs = new LinkedHashMap<>();
    private Set<Integer> lastUsedInputIndexes = new LinkedHashSet<>();
    private Map<String, Integer> prevVarsSnapshot = new HashMap<>();

    private static final Pattern X_TOKEN = Pattern.compile("\\bx(\\d+)\\b");

    // ====== lifecycle ======
    @FXML
    private void initialize() {
        // Program columns
        if (colId != null)    colId.setCellValueFactory(d -> new javafx.beans.property.SimpleIntegerProperty(d.getValue().getId()));
        if (colType != null)  colType.setCellValueFactory(d -> new javafx.beans.property.SimpleStringProperty(d.getValue().getType()));
        if (colLabel != null) colLabel.setCellValueFactory(d -> new javafx.beans.property.SimpleStringProperty(d.getValue().getLabel()));
        if (colText != null)  colText.setCellValueFactory(d -> new javafx.beans.property.SimpleStringProperty(d.getValue().getText()));
        if (colCycles != null)colCycles.setCellValueFactory(d -> new javafx.beans.property.SimpleIntegerProperty(d.getValue().getCycles()));

        // History columns
        if (colRunId != null)     colRunId.setCellValueFactory(d -> new javafx.beans.property.SimpleIntegerProperty(d.getValue().getRunId()));
        if (colRunDegree != null) colRunDegree.setCellValueFactory(d -> new javafx.beans.property.SimpleStringProperty(d.getValue().getDegree()));
        if (colRunInputs != null) colRunInputs.setCellValueFactory(d -> new javafx.beans.property.SimpleStringProperty(d.getValue().getInputsCsv()));
        if (colRunY != null)      colRunY.setCellValueFactory(d -> new javafx.beans.property.SimpleIntegerProperty(d.getValue().getY()));
        if (colRunCycles != null) colRunCycles.setCellValueFactory(d -> new javafx.beans.property.SimpleIntegerProperty(d.getValue().getCycles()));

        // Vars columns
        if (colVarName != null)  colVarName.setCellValueFactory(new PropertyValueFactory<>("name"));
        if (colVarValue != null) colVarValue.setCellValueFactory(new PropertyValueFactory<>("value"));

        // History-chain columns
        if (colHCId != null)    colHCId.setCellValueFactory(new PropertyValueFactory<>("id"));
        if (colHCType != null)  colHCType.setCellValueFactory(new PropertyValueFactory<>("type"));
        if (colHCLabel != null) colHCLabel.setCellValueFactory(new PropertyValueFactory<>("label"));
        if (colHCText != null)  colHCText.setCellValueFactory(new PropertyValueFactory<>("text"));

        if (inputX1 != null) inputX1.setOnAction(e -> onRun());
        if (inputX2 != null) inputX2.setOnAction(e -> onRun());

        if (txtHighlight != null) {
            txtHighlight.textProperty().addListener((obs, o, n) -> applyHighlight(n));
        }

        if (tblProgram != null) {
            tblProgram.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> updateHistoryChain(n));
        }

        if (comboFunction != null) {
            comboFunction.setOnAction(e -> {
                String sel = comboFunction.getSelectionModel().getSelectedItem();
                if (engine instanceof RealEngineAdapter rea) {
                    rea.setSelectedProgramByName(sel);
                }
                refreshAll();
            });
        }

        if (btnNewRun != null) {
            btnNewRun.setOnAction(e -> onNewRun());
        }

        if (tblVars != null) {
            tblVars.setRowFactory(tv -> new TableRow<>() {
                @Override protected void updateItem(VarRow item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setStyle("");
                    } else {
                        Integer prev = prevVarsSnapshot.get(item.getName());
                        if (prev == null) {
                            setStyle("");
                        } else if (!prev.equals(item.getValue())) {
                            setStyle("-fx-background-color: palegreen;");
                        } else {
                            setStyle("");
                        }
                    }
                }
            });
        }

        if (lblDegree != null) {
            lblDegree.setOnMouseClicked(e -> onDegreeClick());
        }

        refreshAll();
    }

    // ====== Menu actions ======
    @FXML private void onLoad() { onOpenFile(); }
    @FXML private void onExit() { Platform.exit(); }

    private Window getWindow() {
        return (lblProgramName != null && lblProgramName.getScene() != null)
                ? lblProgramName.getScene().getWindow() : null;
    }

    private void onOpenFile() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Open S-Emulator program");
        fc.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("XML files", "*.xml"),
                new FileChooser.ExtensionFilter("All files", "*.*")
        );
        Window owner = getWindow();
        File file = (owner != null) ? fc.showOpenDialog(owner) : fc.showOpenDialog(null);
        if (file == null) return;

        Task<Void> loadTask = new Task<>() {
            @Override protected Void call() throws Exception {
                updateProgress(0, 100);
                engine.loadProgram(file.toPath());
                for (int p = 0; p <= 100; p += 5) {
                    Thread.sleep(60);
                    updateProgress(p, 100);
                }
                return null;
            }
        };

        if (progressBar != null) progressBar.progressProperty().bind(loadTask.progressProperty());
        setUiLoading(true);

        loadTask.setOnSucceeded(e -> {
            if (progressBar != null) { progressBar.progressProperty().unbind(); progressBar.setProgress(0); }
            setUiLoading(false);
            populateFunctionCombo();
            onNewRun();
            refreshAll();
        });
        loadTask.setOnFailed(e -> {
            if (progressBar != null) { progressBar.progressProperty().unbind(); progressBar.setProgress(0); }
            setUiLoading(false);
            showError("Failed to load", loadTask.getException());
        });

        new Thread(loadTask, "LoaderTask").start();
    }

    private void setUiLoading(boolean loading) {
        if (btnExpandMinus != null) btnExpandMinus.setDisable(loading);
        if (btnExpandPlus  != null) btnExpandPlus.setDisable(loading);
        if (btnRun         != null) btnRun.setDisable(loading);
        if (btnDebugStart  != null) btnDebugStart.setDisable(loading);
        if (btnStep        != null) btnStep.setDisable(loading);
        if (btnStop        != null) btnStop.setDisable(loading);
        if (btnResume      != null) btnResume.setDisable(loading);
        if (btnShow        != null) btnShow.setDisable(loading);
        if (btnReRun       != null) btnReRun.setDisable(loading);
        if (btnNewRun      != null) btnNewRun.setDisable(loading);
        if (tblProgram     != null) tblProgram.setDisable(loading);
        if (tblHistory     != null) tblHistory.setDisable(loading);
        if (tblVars        != null) tblVars.setDisable(loading);
        if (comboFunction  != null) comboFunction.setDisable(loading);
        if (boxInputs      != null) boxInputs.setDisable(loading);
        if (inputX1        != null) inputX1.setDisable(loading);
        if (inputX2        != null) inputX2.setDisable(loading);
    }

    private void refreshAll() {
        int selectedIndex = -1;
        if (tblProgram != null) {
            selectedIndex = tblProgram.getSelectionModel().getSelectedIndex();
        }

        // טקסטים עליונים
        if (lblProgramName != null) lblProgramName.setText(engine.getProgramName());
        if (lblDegree != null)      lblDegree.setText(engine.getCurrentDegree() + " / " + engine.getMaxDegree());
        if (lblCycles != null)      lblCycles.setText(String.valueOf(engine.getCycles()));

        // תוכנית
        List<InstructionVM> prog = engine.getCurrentProgram();
        if (tblProgram != null) {
            tblProgram.setItems(FXCollections.observableArrayList(prog));
            if (selectedIndex >= 0 && selectedIndex < prog.size()) {
                tblProgram.getSelectionModel().select(selectedIndex);
                tblProgram.scrollTo(selectedIndex);
            }
        }

        buildDynamicInputsIfNeeded(prog);

        // היסטוריה - לפי תוכנית/פונקציה בהקשר
        if (tblHistory != null) tblHistory.setItems(FXCollections.observableArrayList(engine.getHistory()));

        // משתנים
        Map<String,Integer> vars = engine.getVariables();
        List<VarRow> rows = vars.entrySet().stream()
                .map(e -> new VarRow(e.getKey(), e.getValue()))
                .collect(Collectors.toList());
        if (tblVars != null) {
            tblVars.setItems(FXCollections.observableArrayList(rows));
        }

        updateSummaryText(prog);

        InstructionVM selected = (tblProgram != null) ? tblProgram.getSelectionModel().getSelectedItem() : null;
        updateHistoryChain(selected);

        if (txtHighlight != null) applyHighlight(txtHighlight.getText());

        prevVarsSnapshot.clear();
        prevVarsSnapshot.putAll(vars);
    }

    private void populateFunctionCombo() {
        if (comboFunction == null) return;
        if (engine instanceof RealEngineAdapter rea) {
            List<String> items = rea.listSelectablePrograms();
            comboFunction.setItems(FXCollections.observableArrayList(items));
            comboFunction.getSelectionModel().select("(main)");
        } else {
            comboFunction.setItems(FXCollections.observableArrayList("(main)"));
            comboFunction.getSelectionModel().select("(main)");
        }
    }

    // ====== Toolbar actions ======
    @FXML private void onExpandMinus() { engine.expandMinus(); refreshAll(); }
    @FXML private void onExpandPlus()  { engine.expandPlus();  refreshAll(); }

    @FXML
    private void onRun() {
        String csv = buildInputsCsvFromUI();
        engine.runOnce(csv);
        refreshAll();
    }

    @FXML
    private void onShow() {
        HistoryVM sel = (tblHistory != null) ? tblHistory.getSelectionModel().getSelectedItem() : null;
        if (sel == null) {
            showError("Show status", new IllegalStateException("No run selected in history."));
            return;
        }

        Map<String,Integer> snap = sel.getVarsSnapshot();
        if (snap == null || snap.isEmpty()) {
            showError("Show status", new IllegalStateException("No variables snapshot stored for this run."));
            return;
        }

        StringBuilder sb = new StringBuilder();
        snap.forEach((k,v) -> sb.append(k).append(" = ").append(v).append("\n"));

        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.setTitle("Run #" + sel.getRunId() + " – Variables Snapshot");
        a.setHeaderText("Degree: " + sel.getDegree() + " | Inputs: " + sel.getInputsCsv()
                + " | y=" + sel.getY() + " | cycles=" + sel.getCycles());
        TextArea ta = new TextArea(sb.toString());
        ta.setEditable(false);
        ta.setWrapText(false);
        a.getDialogPane().setContent(ta);
        a.getDialogPane().setMinWidth(420);
        a.getDialogPane().setMinHeight(380);
        a.showAndWait();
    }

    @FXML private void onDebugStart() { engine.debugStart(); refreshAll(); }
    @FXML private void onStep()       { engine.debugStep();  refreshAll(); }
    @FXML private void onStop()       { engine.debugStop();  refreshAll(); }
    @FXML private void onResume()     { engine.debugResume();refreshAll(); }

    @FXML
    private void onReRun() {
        HistoryVM sel = (tblHistory != null) ? tblHistory.getSelectionModel().getSelectedItem() : null;
        if (sel == null) {
            showError("Re-run", new IllegalStateException("No run selected in history."));
            return;
        }

        int targetDegree = 0;
        try {
            String degText = sel.getDegree();
            targetDegree = Integer.parseInt(degText.split("/")[0].trim());
        } catch (Exception ignored) {}
        engine.expandToDegree(targetDegree);

        onNewRun();

        prefillInputsFromCsv(sel.getInputsCsv());

        refreshAll();
    }

    @FXML
    private void onNewRun() {
        if (!dynamicInputs.isEmpty()) {
            dynamicInputs.values().forEach(tf -> tf.setText(""));
        } else {
            if (inputX1 != null) inputX1.clear();
            if (inputX2 != null) inputX2.clear();
        }

        if (lblCycles != null) lblCycles.setText("0");

        if (tblVars != null) {
            tblVars.setItems(FXCollections.observableArrayList());
        }
        prevVarsSnapshot.clear();

        engine.debugStop();
        refreshAll();
    }

    @FXML
    private void onDegreeClick() {
        try {
            TextInputDialog dlg = new TextInputDialog(String.valueOf(engine.getCurrentDegree()));
            dlg.setTitle("Set Degree");
            dlg.setHeaderText(null);
            dlg.setContentText("Enter degree [0.." + engine.getMaxDegree() + "]:");
            dlg.getEditor().setPromptText("integer");

            dlg.showAndWait().ifPresent(txt -> {
                try {
                    int want = Integer.parseInt(txt.trim());
                    if (want < 0) want = 0;
                    if (want > engine.getMaxDegree()) want = engine.getMaxDegree();
                    engine.expandToDegree(want);
                    refreshAll();
                } catch (Exception ignore) { }
            });
        } catch (Exception ignore) { }
    }

    // ====== Summary ======
    private void updateSummaryText(List<InstructionVM> prog) {
        if (lblSummary == null) return;
        int total = prog.size();
        long basic = prog.stream().filter(i -> "B".equalsIgnoreCase(i.getType())).count();
        long synth = prog.stream().filter(i -> "S".equalsIgnoreCase(i.getType())).count();
        lblSummary.setText(String.format("Total: %d   |   Basic: %d   |   Synthetic: %d", total, basic, synth));
    }

    private void updateHistoryChain(InstructionVM selected){
        if (tblHistoryChain == null || tblProgram == null) return;

        int row = tblProgram.getSelectionModel().getSelectedIndex();
        if (row < 0){
            tblHistoryChain.setItems(FXCollections.observableArrayList());
            return;
        }

        List<InstructionVM> chain = engine.lineageOfRow(row);
        tblHistoryChain.setItems(FXCollections.observableArrayList(chain));
    }

    private void applyHighlight(String query) {
        if (tblProgram == null) return;
        String q = (query == null ? "" : query.trim().toLowerCase());
        if (q.isEmpty()) {
            tblProgram.setRowFactory(tv -> new TableRow<>());
            return;
        }
        tblProgram.setRowFactory(tv -> new TableRow<>() {
            @Override protected void updateItem(InstructionVM item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setStyle("");
                } else {
                    boolean match = (item.getLabel() != null && item.getLabel().toLowerCase().contains(q))
                                  || (item.getText()  != null && item.getText().toLowerCase().contains(q));
                    setStyle(match ? "-fx-background-color: palegoldenrod;" : "");
                }
            }
        });
    }

    // ====== Dynamic inputs helpers ======
    private void buildDynamicInputsIfNeeded(List<InstructionVM> prog) {
        Set<Integer> used = scanUsedInputs(prog);
        if (used.equals(lastUsedInputIndexes)) return;

        lastUsedInputIndexes = used;

        if (boxInputs == null) {
            if (inputX1 != null) inputX1.setPromptText("x1");
            if (inputX2 != null) inputX2.setPromptText("x2");
            return;
        }

        boxInputs.getChildren().clear();
        dynamicInputs.clear();

        if (used.isEmpty()) {
            TextField tf = new TextField();
            tf.setPromptText("x1");
            tf.setPrefWidth(80);
            dynamicInputs.put("x1", tf);
            boxInputs.getChildren().add(tf);
            return;
        }

        for (int idx : used) {
            String name = "x" + idx;
            TextField tf = new TextField();
            tf.setPromptText(name);
            tf.setPrefWidth(80);
            dynamicInputs.put(name, tf);
            boxInputs.getChildren().add(tf);
        }
    }

    private Set<Integer> scanUsedInputs(List<InstructionVM> prog) {
        Set<Integer> out = new TreeSet<>();
        for (InstructionVM row : prog) {
            String t = row.getText();
            if (t == null) continue;
            Matcher m = X_TOKEN.matcher(t);
            while (m.find()) {
                try {
                    int idx = Integer.parseInt(m.group(1));
                    if (idx > 0) out.add(idx);
                } catch (Exception ignored) {}
            }
        }
        return out;
    }

    private String buildInputsCsvFromUI() {
        if (boxInputs != null && !dynamicInputs.isEmpty()) {
            List<String> names = new ArrayList<>(dynamicInputs.keySet());
            names.sort(Comparator.comparingInt(MainController::xIndexOf));
            List<String> vals = new ArrayList<>();
            for (String n : names) {
                String v = dynamicInputs.get(n).getText();
                vals.add(parseIntSafeStr(v, "0"));
            }
            return String.join(",", vals);
        } else {
            int x1 = parseIntSafe(inputX1 != null ? inputX1.getText() : "", 0);
            int x2 = parseIntSafe(inputX2 != null ? inputX2.getText() : "", 0);
            return x1 + "," + x2;
        }
    }

    private void prefillInputsFromCsv(String csv) {
        List<String> values = new ArrayList<>();
        if (csv != null && !csv.isBlank()) {
            for (String part : csv.split(",")) values.add(part.trim());
        }

        if (boxInputs != null && !dynamicInputs.isEmpty()) {
            List<String> names = new ArrayList<>(dynamicInputs.keySet());
            names.sort(Comparator.comparingInt(MainController::xIndexOf));
            for (int i = 0; i < names.size(); i++) {
                String val = (i < values.size()) ? values.get(i) : "0";
                TextField tf = dynamicInputs.get(names.get(i));
                if (tf != null) tf.setText(val);
            }
        } else {
            String v1 = values.size() > 0 ? values.get(0) : "0";
            String v2 = values.size() > 1 ? values.get(1) : "0";
            if (inputX1 != null) inputX1.setText(v1);
            if (inputX2 != null) inputX2.setText(v2);
        }
    }

    private static int xIndexOf(String xName) {
        try { return Integer.parseInt(xName.substring(1)); } catch (Exception e) { return Integer.MAX_VALUE; }
    }

    private static String parseIntSafeStr(String s, String def) {
        try { return Integer.toString(Integer.parseInt(s.trim())); } catch (Exception e) { return def; }
    }

    // ====== Utils ======
    private static int parseIntSafe(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    private void showError(String title, Throwable ex) {
        Alert a = new Alert(Alert.AlertType.ERROR);
        a.setTitle("Error");
        a.setHeaderText(title);
        a.setContentText(ex == null ? "" : ex.getMessage());
        a.showAndWait();
    }
}
