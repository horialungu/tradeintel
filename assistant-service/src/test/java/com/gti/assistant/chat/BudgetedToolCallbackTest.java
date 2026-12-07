package com.gti.assistant.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

class BudgetedToolCallbackTest {

    @Test
    void callsPassThroughUntilTheBudgetIsSpentThenReturnAStructuredError() {
        ToolCallback delegate = mock(ToolCallback.class);
        ToolDefinition def = mock(ToolDefinition.class);
        when(def.name()).thenReturn("get_price_history");
        when(delegate.getToolDefinition()).thenReturn(def);
        when(delegate.call(any(String.class), any())).thenReturn("{\"ok\":true}");
        ToolTracker tracker = new ToolTracker();
        BudgetedToolCallback tool = new BudgetedToolCallback(delegate, tracker, 2);

        assertThat(tool.call("{}")).isEqualTo("{\"ok\":true}");
        assertThat(tool.call("{}")).isEqualTo("{\"ok\":true}");
        assertThat(tool.call("{}")).contains("tool_budget_exhausted");

        verify(delegate, times(2)).call(any(String.class), any());
        assertThat(tracker.calls()).containsExactly("get_price_history", "get_price_history", "get_price_history");
    }
}
