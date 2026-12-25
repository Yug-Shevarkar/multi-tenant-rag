package com.yug.rag.ingestion;

import java.text.Normalizer;
import java.util.regex.Pattern;

public final class TextCleaner {

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    // 12 or 16 digits in groups of four, like card or ID numbers
    private static final Pattern LONG_NUMBER = Pattern.compile("(?<!\\d)(?:\\d{4}[ -]?){2,3}\\d{4}(?!\\d)");
    private static final Pattern PHONE = Pattern.compile("(?<!\\d)(?:\\+91[ -]?)?[6-9]\\d{4}[ -]?\\d{5}(?!\\d)");

    private TextCleaner() {
    }

    public static String clean(String value) {
        if (value == null) {
            return "";
        }
        String text = Normalizer.normalize(value, Normalizer.Form.NFKC)
                .replaceAll("\\p{Cntrl}", " ")
                .replaceAll("\\s+", " ")
                .trim();
        text = EMAIL.matcher(text).replaceAll("[EMAIL]");
        text = LONG_NUMBER.matcher(text).replaceAll("[NUMBER]");
        return PHONE.matcher(text).replaceAll("[PHONE]");
    }
}