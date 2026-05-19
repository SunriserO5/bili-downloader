package dev.sunriser.bilidownloader.bili;

public final class CredentialUtils {
    private CredentialUtils() {
    }

    public static String cookieHeader(String sessdata) {
        var value = sessdata == null ? "" : sessdata.trim();
        if (value.isEmpty()) {
            return "";
        }
        if (value.contains("SESSDATA=")) {
            return value;
        }
        return "SESSDATA=" + value;
    }

    public static String csrfFromCookie(String cookie) {
        if (cookie == null || cookie.isBlank()) {
            return "";
        }
        for (String part : cookie.split(";")) {
            String trimmed = part.trim();
            if (trimmed.startsWith("bili_jct=")) {
                return trimmed.substring("bili_jct=".length());
            }
        }
        return "";
    }
}
