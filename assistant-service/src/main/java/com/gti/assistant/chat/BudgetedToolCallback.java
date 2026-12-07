package com.gti.assistant.chat;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * Decorator that enforces the tool-call budget in code, so it holds even if the model ignores its instructions,
 * and records every call for the response.
 */
public final class BudgetedToolCallback implements ToolCallback {

    static final String EXHAUSTED = "{\"error\":\"tool_budget_exhausted\",\"message\":\"Answer now with what you have.\"}";

    private final ToolCallback delegate;
    private final ToolTracker tracker;
    private final int max;

    public BudgetedToolCallback(ToolCallback delegate, ToolTracker tracker, int max) {
        this.delegate = delegate;
        this.tracker = tracker;
        this.max = max;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        if (tracker.register(getToolDefinition().name()) > max) {
            return EXHAUSTED;
        }
        return delegate.call(toolInput, toolContext);
    }
}
