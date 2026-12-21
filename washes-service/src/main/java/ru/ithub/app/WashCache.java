package ru.ithub.app;

public interface WashCache {
    String KEY = "washes:all";
    String get();
    void put(String json);
    void clear();
}
