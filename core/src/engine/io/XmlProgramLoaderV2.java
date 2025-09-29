package engine.io;

import engine.program.SProgram;
import engine.program.SProgramImpl;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;


public final class XmlProgramLoaderV2 {

    private final XmlProgramParserJaxb baseParser = new XmlProgramParserJaxb();
    private final FunctionCatalogLoader fnLoader = new FunctionCatalogLoader();

    public SProgram parse(Path xmlPath) throws Exception {
        byte[] bytes = Files.readAllBytes(xmlPath);
        return parseFromBytes(bytes);
    }

    public SProgram parse(InputStream in) throws Exception {
        byte[] bytes = in.readAllBytes();
        return parseFromBytes(bytes);
    }

    private SProgram parseFromBytes(byte[] bytes) throws Exception {
        SProgram program;
        try (ByteArrayInputStream b1 = new ByteArrayInputStream(bytes)) {
            program = baseParser.parse(b1);
        }

        Map<String, SProgram> fnCatalog;
        try (ByteArrayInputStream b2 = new ByteArrayInputStream(bytes)) {
            fnCatalog = fnLoader.load(b2);
        }

        if (fnCatalog == null || fnCatalog.isEmpty()) {
            return program; 
        }

        SProgram withFns = new SProgramImpl(program.name(), program.instructions(), fnCatalog);
        withFns.validate();
        return withFns;
    }
}
