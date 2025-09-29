package ui.engine;

import ui.MainController.HistoryVM;
import ui.MainController.InstructionVM;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

public interface EngineAdapter {
    void loadProgram(Path xmlPath);

    String getProgramName();
    int getMaxDegree();
    int getCurrentDegree();

    void expandToDegree(int degree);
    void expandMinus();
    void expandPlus();

    List<InstructionVM> getCurrentProgram();


    void runOnce(String commaSeparatedInputs);

    int getCycles();
    Map<String,Integer> getVariables();

    void debugStart();
    void debugStep();
    void debugStop();
    void debugResume();

    List<HistoryVM> getHistory();

    List<InstructionVM> lineageOfRow(int rowIndex);
}
