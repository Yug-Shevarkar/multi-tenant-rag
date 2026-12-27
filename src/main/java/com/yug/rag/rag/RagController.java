package com.yug.rag.rag;

import com.yug.rag.audit.AuditLog;
import com.yug.rag.ingestion.TextCleaner;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/ask")
public class RagController {

    public record AskRequest(@NotBlank @Size(max = 500) String question) {
    }

    private final RagService service;
    private final AuditLog audit;

    public RagController(RagService service, AuditLog audit) {
        this.service = service;
        this.audit = audit;
    }

    @PostMapping
    public RagService.Answer ask(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AskRequest request) {
        long start = System.currentTimeMillis();
        RagService.Answer answer = null;
        try {
            answer = service.ask(request.question());
            return answer;
        } finally {
            // failed calls are logged too, as not answered
            boolean answered = answer != null && !answer.citations().isEmpty();
            String cited = answer == null ? "" : answer.citations().stream()
                    .map(c -> c.origin() + "#" + c.recordId())
                    .collect(Collectors.joining(", "));
            audit.record(UUID.fromString(jwt.getSubject()), TextCleaner.clean(request.question()),
                    answered, cited, System.currentTimeMillis() - start);
        }
    }
}