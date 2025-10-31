package com.example.semu.server.store;

import engine.program.SProgram;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;


public class ProgramStore {
    private static final ProgramStore INSTANCE = new ProgramStore();

    private final Map<String, SProgram> byName = new ConcurrentHashMap<>();

    public static ProgramStore get() { return INSTANCE; }

    public boolean has(String name) {
        return name != null && byName.containsKey(name);
    }

    public void put(String name, SProgram program) {
        if (name == null || name.isBlank() || program == null) return;
        byName.put(name, program);
    }

    public SProgram get(String name) {
        if (name == null) return null;
        return byName.get(name);
    }

    public List<String> listNames() {
        List<String> out = new ArrayList<>(byName.keySet());
        Collections.sort(out);
        return out;
    }
}
