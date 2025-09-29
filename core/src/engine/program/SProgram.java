package engine.program;

import engine.instruction.SInstruction;

import java.util.List;
import java.util.Map;

public interface SProgram {
    String name();
    List<SInstruction> instructions();

    default Map<String, SProgram> functions() {
        return Map.of();
    }
 
    default void validate() {  }
}
