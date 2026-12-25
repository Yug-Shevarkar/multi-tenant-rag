package com.yug.rag.search;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/search")
public class SearchController {

    private final Embedder embedder;
    private final SearchRepository repository;

    public SearchController(Embedder embedder, SearchRepository repository) {
        this.embedder = embedder;
        this.repository = repository;
    }

    @GetMapping
    public List<SearchResult> search(@RequestParam String q, @RequestParam(defaultValue = "5") int limit) {
        if (q.isBlank() || q.length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Query must be 1 to 500 characters");
        }
        return repository.hybrid(q, embedder.query(q), Math.clamp(limit, 1, 20));
    }
}