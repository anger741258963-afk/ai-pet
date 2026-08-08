package com.virtualaipet.safety;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;

public final class SafetyTextNormalizer {
    private SafetyTextNormalizer() {}

    public static String normalize(String raw) {
        if (raw == null) return "";
        String nfc = Normalizer.normalize(raw, Normalizer.Form.NFC);
        StringBuilder value = new StringBuilder(nfc.length());
        nfc.codePoints().forEach(codePoint -> {
            int type = Character.getType(codePoint);
            boolean zeroWidth = codePoint == 0x200B || codePoint == 0x200C || codePoint == 0x200D
                || codePoint == 0x2060 || codePoint == 0xFEFF;
            boolean unsafeControl = type == Character.CONTROL && codePoint != '\n' && codePoint != '\t';
            if (!zeroWidth && !unsafeControl) value.appendCodePoint(codePoint);
        });
        return value.toString().trim();
    }

    public static int codePoints(String value) {
        return value == null ? 0 : value.codePointCount(0, value.length());
    }

    public static int utf8Bytes(String value) {
        return value == null ? 0 : value.getBytes(StandardCharsets.UTF_8).length;
    }

    public static double dominantCodePointRatio(String value) {
        if (value == null || value.isEmpty()) return 0;
        var counts = new java.util.HashMap<Integer, Integer>();
        value.codePoints().filter(cp -> !Character.isWhitespace(cp))
            .forEach(cp -> counts.merge(cp, 1, Integer::sum));
        int total = counts.values().stream().mapToInt(Integer::intValue).sum();
        int max = counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        return total == 0 ? 0 : (double) max / total;
    }
}
