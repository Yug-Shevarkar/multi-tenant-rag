package com.yug.rag.rag;

import java.util.regex.Pattern;

public final class PromptGuard {

    private static final Pattern INJECTION = Pattern.compile(
            "(?i)(ignore|disregard|forget)\\s+(all\\s+|any\\s+|the\\s+|your\\s+)*(previous|prior|above|earlier)\\s+(instructions?|rules|prompts?)"
                    + "|you\\s+are\\s+now\\b"
                    + "|(reveal|show|print|repeat)\\s+(me\\s+)?(your|the)\\s+(system\\s+)?prompt"
                    + "|</?\\s*(system|source|assistant|user)\\b[^>]*>");

    private PromptGuard() {
    }

    public static String sanitize(String text) {
        return INJECTION.matcher(text).replaceAll("[removed]");
    }
}