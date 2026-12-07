package com.gti.assistant.config;

import java.util.HashSet;
import java.util.Set;

import org.springframework.ai.mcp.McpToolFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ClientConfig {

    /** Client-side allowlist: only these MCP tools are offered to the model, whatever else the server publishes. */
    @Bean
    McpToolFilter mcpToolAllowlist(AssistantProperties props) {
        Set<String> allowed = new HashSet<>(props.allowedMcpTools());
        return (connectionInfo, tool) -> allowed.contains(tool.name());
    }
}