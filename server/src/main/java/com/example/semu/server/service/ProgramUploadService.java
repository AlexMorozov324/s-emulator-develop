package com.example.semu.server.service;

import com.example.semu.common.dto.FunctionDTO;
import com.example.semu.common.dto.ProgramDTO;
import com.example.semu.server.repo.InMemoryPrograms;
import com.example.semu.server.store.ProgramStore;
import com.example.semu.server.store.InMemoryStore;

// core imports:
import engine.execution.SimpleProgramExpander;
import engine.instruction.InstructionKind;
import engine.instruction.SInstruction;
import engine.instruction.synthetic.JumpEqualFunctionInstruction;
import engine.instruction.synthetic.QuoteInstruction;
import engine.io.XmlProgramParserJaxbV2;
import engine.program.SProgram;

import java.io.InputStream;
import java.util.*;

public class ProgramUploadService {

    private final XmlProgramParserJaxbV2 parser = new XmlProgramParserJaxbV2();
    private final SimpleProgramExpander expander = new SimpleProgramExpander();

    public static class Result {
        public ProgramDTO program;
        public List<FunctionDTO> functions = new ArrayList<>();
        public String error;
    }

    public Result handleUpload(String uploader, InputStream xmlContent) {
        Result r = new Result();
        try {
            SProgram sp = parser.parse(xmlContent);

            String programName = sp.name();
            if (programName == null || programName.isBlank()) {
                r.error = "Program name is missing.";
                return r;
            }

            if (ProgramStore.get().has(programName)) {
                r.error = "Program '" + programName + "' already exists.";
                return r;
            }

            Map<String, SProgram> fns = sp.functions() == null ? Map.of() : sp.functions();

            // Validate that quoted/jump-equal functions already exist in system
            for (SInstruction ins : sp.instructions()) {
                String fname = null;
                if (ins instanceof QuoteInstruction qi) {
                    fname = qi.getFunctionName();
                } else if (ins instanceof JumpEqualFunctionInstruction jef) {
                    fname = jef.getFunctionName();
                }
                if (fname != null && !ProgramStore.get().has(fname)) {
                    r.error = "Unknown function '" + fname + "' referenced from main program; function must already exist in system.";
                    return r;
                }
            }

            // Validate that no incoming function collides with existing one
            for (String newFn : fns.keySet()) {
                if (ProgramStore.get().has(newFn)) {
                    r.error = "Function '" + newFn + "' already exists in system.";
                    return r;
                }
            }

            ProgramDTO p = new ProgramDTO();
            p.name = programName;
            p.uploadedBy = uploader;
            p.degreeMax = computeMaxDegree(sp);
            p.instrCount = (int) sp.instructions().stream()
                    .filter(i -> i.kind() == InstructionKind.BASIC || i.kind() == InstructionKind.SYNTHETIC)
                    .count();
            p.runs = 0;
            p.avgCredits = 0.0;

            List<FunctionDTO> outFns = new ArrayList<>();
            for (Map.Entry<String, SProgram> e : fns.entrySet()) {
                FunctionDTO fd = new FunctionDTO();
                fd.name = e.getKey();
                fd.programName = p.name;
                fd.uploadedBy = uploader;
                fd.degreeMax = computeMaxDegree(e.getValue());
                fd.instrCount = e.getValue().instructions().size();
                outFns.add(fd);
            }

            // Persist programs
            ProgramStore.get().put(programName, sp);
            for (Map.Entry<String, SProgram> e : fns.entrySet()) {
                ProgramStore.get().put(e.getKey(), e.getValue());
            }

            InMemoryPrograms.putProgram(p);
            for (FunctionDTO fd : outFns) InMemoryPrograms.putFunction(fd);

            // ---- NEW: stats tracking ----
            InMemoryStore.get().touchUser(uploader);
            InMemoryStore.get().incUploadedMain(uploader, 1);
            InMemoryStore.get().incUploadedFunctions(uploader, outFns.size());
            // -----------------------------

            r.program = p;
            r.functions = outFns;
            return r;

        } catch (Exception ex) {
            r.error = "Failed to parse/validate XML: " + ex.getMessage();
            return r;
        }
    }

    private int computeMaxDegree(SProgram base) {
        try {
            var m = SimpleProgramExpander.class.getMethod("maxSupportedDegree", SProgram.class);
            SimpleProgramExpander probe = new SimpleProgramExpander();
            Object ret = m.invoke(probe, base);
            if (ret instanceof Integer mi) return Math.max(0, mi);
        } catch (Throwable ignored) { }
        final int HARD = 15;
        int d = 0;
        SProgram cur = base;
        while (d < HARD) {
            boolean hasSynth = cur.instructions().stream().anyMatch(i -> i.kind() == InstructionKind.SYNTHETIC);
            if (!hasSynth) break;
            d++;
            cur = new SimpleProgramExpander().expand(base, d);
        }
        return d;
    }
}
