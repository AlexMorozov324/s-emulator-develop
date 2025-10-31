package com.example.semu.server.store;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryStore {
    private static final InMemoryStore INSTANCE = new InMemoryStore();
    public static InMemoryStore get() { return INSTANCE; }

    private final Set<String> activeUsers = ConcurrentHashMap.newKeySet();
    private final Map<String, Integer> userCredits = new ConcurrentHashMap<>();

    // === stats ===
    private final Map<String, Integer> uploadedMain = new ConcurrentHashMap<>();
    private final Map<String, Integer> uploadedFunctions = new ConcurrentHashMap<>();
    private final Map<String, Integer> runCount = new ConcurrentHashMap<>();
    private final Map<String, Integer> debugRunCount = new ConcurrentHashMap<>();

    private InMemoryStore() {}

    public void touchUser(String user) {
        if (user == null || user.isBlank()) return;
        activeUsers.add(user);
        userCredits.putIfAbsent(user, 100);
        uploadedMain.putIfAbsent(user, 0);
        uploadedFunctions.putIfAbsent(user, 0);
        runCount.putIfAbsent(user, 0);
        debugRunCount.putIfAbsent(user, 0);
    }

    public List<String> getActiveUsers() {
        return new ArrayList<>(activeUsers);
    }

    public int getCredits(String user) {
        return userCredits.getOrDefault(user, 0);
    }

    public void setCredits(String user, int credits) {
        userCredits.put(user, Math.max(0, credits));
    }

    /** הוספת קרדיטים (טעינה) */
    public synchronized int addCredits(String user, int amount) {
        if (user == null || user.isBlank() || amount <= 0) {
            return getCredits(user);
        }
        int cur = userCredits.getOrDefault(user, 0);
        int next = cur + amount;
        userCredits.put(user, next);
        return next;
    }

    // === credits & runs ===
    public synchronized void deductCredits(String user, int amount) {
        int cur = userCredits.getOrDefault(user, 0);
        int next = Math.max(0, cur - Math.max(0, amount));
        userCredits.put(user, next);
    }

    public void recordRun(String user, boolean debug) {
        if (debug) {
            debugRunCount.merge(user, 1, Integer::sum);
        } else {
            runCount.merge(user, 1, Integer::sum);
        }
    }

    // === upload counters ===
    public void incUploadedMain(String user, int delta) {
        if (user == null) return;
        uploadedMain.merge(user, Math.max(0, delta), Integer::sum);
    }

    public void incUploadedFunctions(String user, int delta) {
        if (user == null) return;
        uploadedFunctions.merge(user, Math.max(0, delta), Integer::sum);
    }

    // snapshot for stats servlet
    public List<UserStats> snapshotStats() {
        List<UserStats> out = new ArrayList<>();
        Set<String> all = new HashSet<>();
        all.addAll(activeUsers);
        all.addAll(userCredits.keySet());
        all.addAll(uploadedMain.keySet());
        all.addAll(uploadedFunctions.keySet());
        all.addAll(runCount.keySet());
        all.addAll(debugRunCount.keySet());
        for (String u : all) {
            out.add(new UserStats(
                    u,
                    uploadedMain.getOrDefault(u, 0),
                    uploadedFunctions.getOrDefault(u, 0),
                    userCredits.getOrDefault(u, 0),
                    runCount.getOrDefault(u, 0),
                    debugRunCount.getOrDefault(u, 0)
            ));
        }
        out.sort(Comparator.comparing(s -> s.user));
        return out;
    }

    // simple DTO
    public static class UserStats {
        public final String user;
        public final int uploadedMain;
        public final int uploadedFunctions;
        public final int credits;
        public final int runs;
        public final int debugRuns;

        public UserStats(String user, int uploadedMain, int uploadedFunctions, int credits, int runs, int debugRuns) {
            this.user = user;
            this.uploadedMain = uploadedMain;
            this.uploadedFunctions = uploadedFunctions;
            this.credits = credits;
            this.runs = runs;
            this.debugRuns = debugRuns;
        }
    }
}
