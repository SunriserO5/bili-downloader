package dev.sunriser.bilidownloader.wbi;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

public final class WbiSigner {
    private static final int[] MIXIN_KEY_ENC_TAB = {
            46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
            27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
            37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
            22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52
    };

    private WbiSigner() {
    }

    public static String mixinKey(String imgKey, String subKey) {
        String raw = imgKey + subKey;
        StringBuilder builder = new StringBuilder(32);
        for (int i : MIXIN_KEY_ENC_TAB) {
            builder.append(raw.charAt(i));
            if (builder.length() == 32) {
                break;
            }
        }
        return builder.toString();
    }

    public static Map<String, String> sign(Map<String, ?> rawParams, String imgKey, String subKey) {
        return sign(rawParams, imgKey, subKey, Instant.now().getEpochSecond());
    }

    public static Map<String, String> sign(Map<String, ?> rawParams, String imgKey, String subKey, long wts) {
        Map<String, String> params = new LinkedHashMap<>();
        rawParams.forEach((key, value) -> {
            if (value != null) {
                params.put(key, String.valueOf(value));
            }
        });
        params.put("wts", String.valueOf(wts));

        String sortedQuery = params.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> encode(entry.getKey()) + "=" + encode(filterValue(entry.getValue())))
                .collect(Collectors.joining("&"));
        String wRid = md5(sortedQuery + mixinKey(imgKey, subKey));

        Map<String, String> signed = new LinkedHashMap<>(params);
        signed.put("w_rid", wRid);
        return signed;
    }

    public static String toQuery(Map<String, ?> params) {
        return params.entrySet().stream()
                .filter(entry -> entry.getValue() != null)
                .map(entry -> encode(entry.getKey()) + "=" + encode(String.valueOf(entry.getValue())))
                .collect(Collectors.joining("&"));
    }

    private static String filterValue(String value) {
        return value.replace("!", "")
                .replace("'", "")
                .replace("(", "")
                .replace(")", "")
                .replace("*", "");
    }

    private static String encode(String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        StringBuilder out = new StringBuilder(bytes.length);
        for (byte b : bytes) {
            int c = b & 0xff;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_' || c == '.' || c == '~') {
                out.append((char) c);
            } else {
                out.append('%');
                String hex = Integer.toHexString(c).toUpperCase();
                if (hex.length() == 1) {
                    out.append('0');
                }
                out.append(hex);
            }
        }
        return out.toString();
    }

    private static String md5(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            byte[] bytes = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 is not available", e);
        }
    }
}
