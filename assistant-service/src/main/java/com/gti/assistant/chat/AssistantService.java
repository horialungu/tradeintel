package com.gti.assistant.chat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import com.gti.assistant.chat.SessionStore.Turn;
import com.gti.assistant.config.AssistantProperties;
import com.gti.assistant.rag.RagClient;
import com.gti.assistant.rag.RagClient.Passage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

@Service
public class AssistantService {

    public record Filters(String commodity, String category, String country, Integer yearFrom) {
    }

    public record Request(String sessionId, String question, Filters filters) {
    }

    public record Source(String docId, String title, String source, Integer version, Integer pageFrom, Integer pageTo,
            String header, String snippet) {
    }

    public record Response(String sessionId, String answer, List<Source> sources, boolean marketDataUsed,
            List<String> toolCalls, boolean grounded, List<String> warnings) {
    }

    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);
    private static final Pattern SESSION_ID = Pattern.compile("[A-Za-z0-9-]{1,64}");

    private final RagClient rag;
    private final ModelGateway model;
    private final ObjectProvider<SyncMcpToolCallbackProvider> mcpTools;
    private final SessionStore sessions;
    private final AssistantProperties props;

    public AssistantService(RagClient rag, ModelGateway model, ObjectProvider<SyncMcpToolCallbackProvider> mcpTools,
            SessionStore sessions, AssistantProperties props) {
        this.rag = rag;
        this.model = model;
        this.mcpTools = mcpTools;
        this.sessions = sessions;
        this.props = props;
    }

    public Response chat(Request request) {
        if (request == null) {
            throw new IllegalArgumentException("request body is required");
        }
        String question = validateQuestion(request.question());
        String sessionId = sessionId(request.sessionId());
        String masked = PiiMasker.mask(question);
        Filters f = request.filters() == null ? new Filters(null, null, null, null) : request.filters();
        List<String> warnings = new ArrayList<>();

        // 1. Documents (RAG). A failure here degrades the answer, it does not stop it.
        List<Passage> passages = List.of();
        boolean grounded = false;
        try {
            RagClient.Result r = rag.search(new RagClient.Filters(masked, f.commodity(), f.category(), f.country(),
                    f.yearFrom()));
            passages = r.passages() == null ? List.of() : r.passages();
            grounded = r.grounded();
            if (r.warnings() != null) {
                warnings.addAll(r.warnings());
            }
        }
        catch (RuntimeException ex) {
            log.warn("Document search failed, continuing without documents: {}", ex.getMessage());
            warnings.add("Document search is unavailable, so no document sources were used.");
        }

        // 2. Market data tools over MCP, with a code-enforced call budget.
        ToolTracker tracker = new ToolTracker();
        List<ToolCallback> tools = budgetedTools(tracker, warnings);

        // 3. Answer.
        String answer;
        try {
            answer = model.complete(Prompts.SYSTEM, Prompts.user(masked, passages, sessions.recent(sessionId,
                    props.historyTurns())), tools);
        }
        catch (RuntimeException ex) {
            log.error("LLM call failed: {}", ex.getMessage());
            throw new IllegalStateException("The language model is unavailable right now. Please try again.", ex);
        }
        if (answer == null || answer.isBlank()) {
            throw new IllegalStateException("The language model returned an empty answer.");
        }

        sessions.add(sessionId, new Turn(masked, answer, Instant.now()));
        boolean marketData = tracker.used() > 0;
        if (!grounded && !marketData) {
            warnings.add("The answer is not backed by any retrieved document or market-data tool result.");
        }
        log.info("Chat session={} passages={} toolCalls={}", sessionId, passages.size(), tracker.calls());
        return new Response(sessionId, answer, sources(passages), marketData, tracker.calls(), grounded, warnings);
    }

    public List<Turn> session(String sessionId) {
        return SESSION_ID.matcher(sessionId).matches() ? sessions.all(sessionId) : List.of();
    }

    private List<ToolCallback> budgetedTools(ToolTracker tracker, List<String> warnings) {
        SyncMcpToolCallbackProvider provider = mcpTools.getIfAvailable();
        if (provider == null) {
            warnings.add("Market-data tools are unavailable.");
            return List.of();
        }
        List<ToolCallback> out = new ArrayList<>();
        for (ToolCallback t : provider.getToolCallbacks()) {
            out.add(new BudgetedToolCallback(t, tracker, props.maxToolCalls()));
        }
        if (out.isEmpty()) {
            warnings.add("Market-data tools are unavailable.");
        }
        return out;
    }

    private String validateQuestion(String q) {
        if (q == null || q.isBlank()) {
            throw new IllegalArgumentException("question must not be empty");
        }
        if (q.length() > props.maxQuestionChars()) {
            throw new IllegalArgumentException("question is too long (max " + props.maxQuestionChars() + " characters)");
        }
        return q.strip();
    }

    private static String sessionId(String given) {
        if (given == null || given.isBlank()) {
            return UUID.randomUUID().toString();
        }
        if (!SESSION_ID.matcher(given).matches()) {
            throw new IllegalArgumentException("sessionId may contain only letters, digits and dashes (max 64)");
        }
        return given;
    }

    private static List<Source> sources(List<Passage> passages) {
        Map<String, Source> unique = new LinkedHashMap<>();
        for (Passage p : passages) {
            String snippet = p.text().length() > 240 ? p.text().substring(0, 240) + "..." : p.text();
            unique.putIfAbsent(p.header(), new Source(p.docId(), p.title(), p.source(), p.version(), p.pageFrom(),
                    p.pageTo(), p.header(), snippet));
        }
        return new ArrayList<>(unique.values());
    }
}
