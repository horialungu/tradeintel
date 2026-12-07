package com.gti.assistant.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.assistant")
public record AssistantProperties(
        @DefaultValue("rag-service") String ragServiceId,
        @DefaultValue("8") int maxToolCalls,
        @DefaultValue("6") int historyTurns,
        @DefaultValue("1000") int maxQuestionChars,
        @DefaultValue("20") int ragTimeoutSeconds,
        @DefaultValue({ "list_commodities", "get_price_history", "get_trade_flows", "compare_commodities" })
        List<String> allowedMcpTools) {
}
