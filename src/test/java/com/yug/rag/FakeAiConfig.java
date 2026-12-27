package com.yug.rag;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Configuration
public class FakeAiConfig {

    @Bean
    ChatModel chatModel() {
        return new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                return new ChatResponse(List.of(new Generation(new AssistantMessage("Test answer [1]."))));
            }
        };
    }

    // counts words into 768 slots: texts that share words get similar vectors
    @Bean
    EmbeddingModel embeddingModel() {
        return new EmbeddingModel() {
            @Override
            public EmbeddingResponse call(EmbeddingRequest request) {
                List<Embedding> result = new ArrayList<>();
                for (String text : request.getInstructions()) {
                    result.add(new Embedding(vector(text), result.size()));
                }
                return new EmbeddingResponse(result);
            }

            @Override
            public float[] embed(Document document) {
                return vector(document.getText());
            }
        };
    }

    private static float[] vector(String text) {
        float[] values = new float[768];
        values[0] = 0.01f;
        for (String word : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (!word.isEmpty()) {
                values[1 + Math.floorMod(word.hashCode(), 767)]++;
            }
        }
        return values;
    }
}