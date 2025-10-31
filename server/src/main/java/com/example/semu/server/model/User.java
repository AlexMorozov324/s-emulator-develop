package com.example.semu.server.model;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

public class User {
    private final String name;
    private final long connectedSinceEpochMs;

    private final AtomicInteger credits = new AtomicInteger(0);
    private final AtomicInteger consumedCredits = new AtomicInteger(0);
    private final AtomicInteger programsContributed = new AtomicInteger(0);
    private final AtomicInteger functionsContributed = new AtomicInteger(0);
    private final AtomicInteger runsCount = new AtomicInteger(0);

    public User(String name) {
        this.name = name;
        this.connectedSinceEpochMs = Instant.now().toEpochMilli();
    }

    public String getName() { return name; }
    public long getConnectedSinceEpochMs() { return connectedSinceEpochMs; }

    public int getCredits() { return credits.get(); }
    public int getConsumedCredits() { return consumedCredits.get(); }
    public int getProgramsContributed() { return programsContributed.get(); }
    public int getFunctionsContributed() { return functionsContributed.get(); }
    public int getRunsCount() { return runsCount.get(); }

    public void addCredits(int amount) {
        if (amount > 0) credits.addAndGet(amount);
    }


    public boolean charge(int amount) {
        if (amount <= 0) return true;
        while (true) {
            int cur = credits.get();
            if (cur < amount) return false;
            if (credits.compareAndSet(cur, cur - amount)) {
                consumedCredits.addAndGet(amount);
                return true;
            }
        }
    }

    public void incRuns() { runsCount.incrementAndGet(); }
    public void incProgramsContributed() { programsContributed.incrementAndGet(); }
    public void incFunctionsContributed() { functionsContributed.incrementAndGet(); }
}
