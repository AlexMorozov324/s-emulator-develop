package engine.io;

import engine.program.SProgram;

import java.io.InputStream;
import java.nio.file.Path;

public interface ProgramParser {
    SProgram parse(Path path) throws ProgramParseException;

    default SProgram parse(String path) throws ProgramParseException {
        return parse(Path.of(path));
    }

    default SProgram parse(InputStream in) throws ProgramParseException {
        throw new UnsupportedOperationException("parse(InputStream) not implemented");
    }
}
