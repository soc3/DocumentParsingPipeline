package com.ey.documentparsingpipeline.validation;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;

public final class IndianNumberWords {
    private static final Map<String, Integer> WORD_VALUES = new HashMap<>();

    static {
        String[] units = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
        for (int unitIndex = 0; unitIndex < units.length; unitIndex++) WORD_VALUES.put(units[unitIndex], unitIndex);
        String[] tens = {"twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};
        for (int tensIndex = 0; tensIndex < tens.length; tensIndex++) WORD_VALUES.put(tens[tensIndex], (tensIndex + 2) * 10);
    }

    private IndianNumberWords() {
    }

    public static OptionalLong parse(String words) {
        try {
            long total = 0, group = 0;
            for (String token : words.toLowerCase(Locale.ROOT).replaceAll("[^a-z ]", " ").split("\\s+")) {
                if (token.isBlank() || token.equals("and") || token.equals("rupees") || token.equals("rupee") || token.equals("only"))
                    continue;
                if (WORD_VALUES.containsKey(token)) group += WORD_VALUES.get(token);
                else if (token.equals("hundred")) group = Math.max(1, group) * 100;
                else if (token.equals("thousand")) {
                    total += group * 1_000;
                    group = 0;
                } else if (token.equals("lakh") || token.equals("lakhs")) {
                    total += group * 100_000;
                    group = 0;
                } else if (token.equals("crore") || token.equals("crores")) {
                    total += group * 10_000_000;
                    group = 0;
                } else return OptionalLong.empty();
            }
            return OptionalLong.of(total + group);
        } catch (Exception exception) {
            return OptionalLong.empty();
        }
    }
}
