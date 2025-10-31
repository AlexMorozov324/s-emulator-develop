package com.example.semu.server.repo;

import com.example.semu.server.model.User;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class UserRegistry {
    private static final UserRegistry INSTANCE = new UserRegistry();
    public static UserRegistry get() { return INSTANCE; }

    private final Map<String, User> users = new ConcurrentHashMap<>();

    private UserRegistry() {}

    public User getOrCreate(String name) {
        String key = name.trim().toLowerCase();
        return users.computeIfAbsent(key, k -> new User(name.trim()));
    }

    public Collection<User> listActive() {
        return users.values();
    }
}
