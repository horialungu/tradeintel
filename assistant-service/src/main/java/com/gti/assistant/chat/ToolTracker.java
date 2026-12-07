package com.gti.assistant.chat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Per-request record of which tools the model called. Thread-safe because tool calls may run in parallel. */
public final class ToolTracker {

    private final List<String> calls = Collections.synchronizedList(new ArrayList<>());

    /** Registers a call and returns how many calls were made so far, including this one. */
    public int register(String toolName) {
        calls.add(toolName);
        return calls.size();
    }

    public List<String> calls() {
        synchronized (calls) {
            return List.copyOf(calls);
        }
    }

    public int used() {
        return calls.size();
    }
}
