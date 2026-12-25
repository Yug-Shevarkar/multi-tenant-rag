package com.yug.rag.search;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

@Component
public class Embedder {

    private final EmbeddingModel model;

    public Embedder(EmbeddingModel model) {
        this.model = model;
    }

    public List<String> documents(List<String> texts) {
        if (texts.isEmpty()) {
            return List.of();
        }
        return model.embed(texts).stream().map(Arrays::toString).toList();
    }

    public String query(String question) {
        return Arrays.toString(model.embed(question));
    }
}