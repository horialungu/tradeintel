package com.gti.assistant.chat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

/** Keeps the last conversations in memory (bounded). Sessions are lost on restart, which is fine for this project. */
@Component
public class SessionStore {

    public record Turn(String question, String answer, Instant at) {
    }

    private static final int MAX_SESSIONS = 500;
    private static final int MAX_TURNS = 50;

    private final Map<String, List<Turn>> sessions = Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<Turn>> eldest) {
                    return size() > MAX_SESSIONS;
                }
            });

    public void add(String sessionId, Turn turn) {
        List<Turn> turns = sessions.computeIfAbsent(sessionId, k -> Collections.synchronizedList(new ArrayList<>()));
        turns.add(turn);
        synchronized (turns) {
            while (turns.size() > MAX_TURNS) {
                turns.remove(0);
            }
        }
    }

    public List<Turn> recent(String sessionId, int n) {
        List<Turn> turns = sessions.get(sessionId);
        if (turns == null) {
            return List.of();
        }
        synchronized (turns) {
            return List.copyOf(turns.subList(Math.max(0, turns.size() - n), turns.size()));
        }
    }

    public List<Turn> all(String sessionId) {
        return recent(sessionId, MAX_TURNS);
    }
}
