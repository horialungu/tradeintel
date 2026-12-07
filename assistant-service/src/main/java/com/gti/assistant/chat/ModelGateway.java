package com.gti.assistant.chat;

import java.util.List;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

/** The only place that talks to the LLM, kept thin so the rest of the chat flow can be tested with a fake. */
@Component
public class ModelGateway {

    private final ChatClient chat;

    public ModelGateway(ChatClient.Builder builder) {
        this.chat = builder.build();
    }

    public String complete(String system, String user, List<ToolCallback> tools) {
        return chat.prompt().system(system).user(user).toolCallbacks(tools).call().content();
    }
}
