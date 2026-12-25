package com.yug.rag.rag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ask")
public class RagController {

    public record AskRequest(@NotBlank @Size(max = 500) String question) {
    }

    private final RagService service;

    public RagController(RagService service) {
        this.service = service;
    }

    @PostMapping
    public RagService.Answer ask(@Valid @RequestBody AskRequest request) {
        return service.ask(request.question());
    }
}