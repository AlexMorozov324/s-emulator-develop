package engine.io;

import engine.program.SProgram;
import engine.io.jaxb.ObjectFactory;
import engine.io.jaxb.SInstruction;
import engine.io.jaxb.SInstructionArgument;
import engine.io.jaxb.SInstructionArguments;
import engine.io.jaxb.SInstructions;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.Unmarshaller;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public class XmlProgramParserJaxb implements ProgramParser {

    @Override
    public SProgram parse(Path path) throws ProgramParseException {
        try (InputStream in = Files.newInputStream(path)) {
            return parse(in);
        } catch (Exception e) {
            throw new ProgramParseException("Failed to read XML from " + path, e);
        }
    }

    @Override
    public SProgram parse(InputStream in) throws ProgramParseException {
        try {
            JAXBContext context = JAXBContext.newInstance(
                    engine.io.jaxb.SProgram.class,
                    SInstructions.class,
                    SInstruction.class,
                    SInstructionArguments.class,
                    SInstructionArgument.class,
                    ObjectFactory.class
            );
            Unmarshaller unmarshaller = context.createUnmarshaller();
            engine.io.jaxb.SProgram xmlProgram =
                    (engine.io.jaxb.SProgram) unmarshaller.unmarshal(in);
            return XmlJaxbMapper.toModel(xmlProgram);
        } catch (Exception e) {
            throw new ProgramParseException("Failed to parse XML program", e);
        }
    }
}
