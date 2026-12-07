package com.gti.assistant.api;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.gti.assistant.chat.AssistantService;
import com.gti.assistant.chat.SessionStore.Turn;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestController
@RequestMapping("/api/ai")
public class ChatController {

    private final AssistantService assistant;

    public ChatController(AssistantService assistant) {
        this.assistant = assistant;
    }

    @PostMapping("/chat")
    public AssistantService.Response chat(@RequestBody AssistantService.Request request) {
        return assistant.chat(request);
    }

    @GetMapping("/sessions/{id}")
    public List<Turn> session(@PathVariable String id) {
        return assistant.session(id);
    }

    @RestControllerAdvice
    static class Errors {

        private static final Logger log = LoggerFactory.getLogger(Errors.class);

        @ExceptionHandler(IllegalArgumentException.class)
        ResponseEntity<Map<String, Object>> badRequest(IllegalArgumentException ex) {
            return body(HttpStatus.BAD_REQUEST, ex.getMessage());
        }

        @ExceptionHandler(IllegalStateException.class)
        ResponseEntity<Map<String, Object>> unavailable(IllegalStateException ex) {
            log.error("Assistant error: {}", ex.getMessage());
            return body(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
        }

        private static ResponseEntity<Map<String, Object>> body(HttpStatus status, String message) {
            Map<String, Object> b = new LinkedHashMap<>();
            b.put("timestamp", Instant.now().toString());
            b.put("status", status.value());
            b.put("message", message);
            return ResponseEntity.status(status).body(b);
        }
    }
}
