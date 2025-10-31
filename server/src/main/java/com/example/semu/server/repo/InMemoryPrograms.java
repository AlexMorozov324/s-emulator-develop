package com.example.semu.server.repo;

import com.example.semu.common.dto.FunctionDTO;
import com.example.semu.common.dto.ProgramDTO;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class InMemoryPrograms {
    private static final Map<String, ProgramDTO> programs = new ConcurrentHashMap<>();
    private static final Map<String, FunctionDTO> functions = new ConcurrentHashMap<>();
    private static final Map<String, Integer> programRuns = new ConcurrentHashMap<>();
    private static final Map<String, Long> programCreditsSum = new ConcurrentHashMap<>();

    private InMemoryPrograms(){}

    // Programs
    public static synchronized boolean hasProgram(String name) { return programs.containsKey(name); }
    public static synchronized void putProgram(ProgramDTO p) { programs.put(p.name, p); }
    public static synchronized ProgramDTO getProgram(String name) { return programs.get(name); }
    public static synchronized Collection<ProgramDTO> allPrograms() { return new ArrayList<>(programs.values()); }

    // Functions
    public static synchronized boolean hasFunction(String funcName) { return functions.containsKey(funcName); }
    public static synchronized void putFunction(FunctionDTO f) { functions.put(f.name, f); }
    public static synchronized Collection<FunctionDTO> allFunctions() { return new ArrayList<>(functions.values()); }

    public static synchronized void recordRun(String programName, long credits) {
        programRuns.merge(programName, 1, Integer::sum);
        programCreditsSum.merge(programName, credits, Long::sum);
        ProgramDTO p = programs.get(programName);
        if (p != null) {
            p.runs = programRuns.getOrDefault(programName, 0);
            long sum = programCreditsSum.getOrDefault(programName, 0L);
            p.avgCredits = (p.runs == 0) ? 0 : (sum * 1.0 / p.runs);
        }
    }
}
