package com.yug.rag.ingestion;

import java.util.ArrayList;
import java.util.List;

public final class Chunker {

    public static final int SIZE = 800;
    public static final int OVERLAP = 100;

    private Chunker() {
    }

    public static List<String> split(String text) {
        List<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(start + SIZE, text.length());
            if (end < text.length()) {
                // prefer to cut at a space, not in the middle of a word
                int space = text.lastIndexOf(' ', end);
                if (space > start + SIZE / 2) {
                    end = space;
                }
            }
            chunks.add(text.substring(start, end).trim());
            if (end == text.length()) {
                break;
            }
            start = end - OVERLAP;
        }
        return chunks;
    }
}