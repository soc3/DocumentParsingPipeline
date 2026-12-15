package com.ey.documentparsingpipeline.privacy;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class PiiDetector {
    private static final Pattern PAN = Pattern.compile("(?i)\\b[A-Z]{5}[0-9]{4}[A-Z]\\b");
    private static final Pattern AADHAAR = Pattern.compile("(?<!\\d)(?:\\d{4}[ -]?){2}\\d{4}(?!\\d)");
    private static final Pattern PHONE = Pattern.compile("(?<!\\d)(?:\\+91[ -]?)?[6-9]\\d{9}(?!\\d)");
    private static final Pattern EMAIL = Pattern.compile("(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b");
    private static final Pattern IFSC = Pattern.compile("(?i)\\b[A-Z]{4}0[A-Z0-9]{6}\\b");
    private static final Pattern PIN = Pattern.compile("(?<!\\d)[1-9]\\d{5}(?!\\d)");
    private static final Pattern CONTEXT_ID = Pattern.compile("(?i)(?:consumer|account|survey|meter|aadhaar|uid)\\s*(?:no\\.?|number|#)?\\s*[:=-]?\\s*([A-Z0-9/-]{3,})");
    private static final Pattern NAMED_VALUE = Pattern.compile("(?im)(?:consumer\\s*name|seller|buyer|purchaser|vendor|witness|name)\\s*[:=-]\\s*([^\\n,;]{3,80})");
    private static final Pattern ADDRESS_VALUE = Pattern.compile("(?im)(?:service\\s*address|address|property\\s*address)\\s*[:=-]\\s*([^\\n]{8,160})");
    private static final Pattern REDACTION_TOKEN = Pattern.compile("^<[A-Z][A-Z0-9_]*_[0-9]+>$");

    public List<DetectedPii> detect(String text) {
        List<DetectedPii> detectedMatches = new ArrayList<>();
        add(text, PAN, "PAN", detectedMatches);
        Matcher aadhaarMatcher = AADHAAR.matcher(text);
        while (aadhaarMatcher.find()) {
            String aadhaarDigits = aadhaarMatcher.group().replaceAll("\\D", "");
            if (aadhaarDigits.length() == 12 && Verhoeff.isValid(aadhaarDigits))
                detectedMatches.add(new DetectedPii(aadhaarMatcher.group(), "AADHAAR", aadhaarMatcher.start(), aadhaarMatcher.end()));
        }
        add(text, PHONE, "PHONE", detectedMatches);
        add(text, EMAIL, "EMAIL", detectedMatches);
        add(text, IFSC, "IFSC", detectedMatches);
        add(text, PIN, "PINCODE", detectedMatches);
        Matcher contextIdMatcher = CONTEXT_ID.matcher(text);
        while (contextIdMatcher.find()) {
            String contextId = contextIdMatcher.group(1);
            int startIndex = contextIdMatcher.start(1);
            if (!isRedactionToken(contextId))
                detectedMatches.add(new DetectedPii(contextId, "CONTEXT_ID", startIndex, startIndex + contextId.length()));
        }
        Matcher names = NAMED_VALUE.matcher(text);
        while (names.find()) {
            String rawName = names.group(1);
            String matchedName = rawName.strip();
            if (isRedactionToken(matchedName)) continue;
            int startIndex = names.start(1) + rawName.length() - rawName.stripLeading().length();
            detectedMatches.add(new DetectedPii(matchedName, "PERSON", startIndex, startIndex + matchedName.length()));
        }
        Matcher addresses = ADDRESS_VALUE.matcher(text);
        while (addresses.find()) {
            String rawAddress = addresses.group(1);
            String matchedAddress = rawAddress.strip();
            if (isRedactionToken(matchedAddress)) continue;
            int startIndex = addresses.start(1) + rawAddress.length() - rawAddress.stripLeading().length();
            detectedMatches.add(new DetectedPii(matchedAddress, "ADDRESS", startIndex, startIndex + matchedAddress.length()));
        }
        detectedMatches.sort(Comparator.comparingInt(DetectedPii::start));
        List<DetectedPii> deduplicatedMatches = new ArrayList<>();
        int currentEnd = -1;
        for (DetectedPii detectedMatch : detectedMatches) {
            if (detectedMatch.start() >= currentEnd) {
                deduplicatedMatches.add(detectedMatch);
                currentEnd = detectedMatch.end();
            }
        }
        return deduplicatedMatches;
    }

    private boolean isRedactionToken(String value) {
        return REDACTION_TOKEN.matcher(value).matches();
    }

    private void add(String text, Pattern pattern, String type, List<DetectedPii> detectedMatches) {
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) detectedMatches.add(new DetectedPii(matcher.group(), type, matcher.start(), matcher.end()));
    }
}
