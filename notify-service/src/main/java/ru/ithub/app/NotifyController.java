package ru.ithub.app;

import java.time.Instant;
import java.util.*;
import org.slf4j.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class NotifyController {
    private static final Logger log = LoggerFactory.getLogger(NotifyController.class);
    private final Deque<String> messages = new ArrayDeque<>();

    @PostMapping("/notify")
    public synchronized ResponseEntity<?> accept(@RequestBody Map<String,String> input) {
        String text = input.get("message");
        if (text == null || text.isBlank() || text.length() > 400)
            return ResponseEntity.badRequest().body(Map.of("error","Нужно сообщение до 400 символов"));
        text = text.replaceAll("[\\p{Cntrl}]", " ");
        if (messages.size() == 500) messages.removeFirst();
        messages.addLast(Instant.now() + " " + text);
        log.info("УВЕДОМЛЕНИЕ для «SMS-шлюз»: {}", text);
        return ResponseEntity.accepted().body(Map.of("status","sent","total",messages.size()));
    }

    @GetMapping("/notifications")
    public synchronized List<String> all() { return List.copyOf(messages); }
}
