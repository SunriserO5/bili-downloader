package dev.sunriser.bilidownloader.bili;

import com.fasterxml.jackson.databind.JsonNode;

public final class Jsons {
    private Jsons() {
    }

    public static JsonNode payload(JsonNode root) {
        if (root == null) {
            return null;
        }
        if (root.hasNonNull("data")) {
            return root.path("data");
        }
        if (root.hasNonNull("result")) {
            return root.path("result");
        }
        return root;
    }

    public static long longOrNullAsZero(JsonNode node) {
        return node == null || node.isMissingNode() || node.isNull() ? 0 : node.asLong();
    }

    public static String text(JsonNode node, String fallback) {
        return node == null || node.isMissingNode() || node.isNull() ? fallback : node.asText(fallback);
    }
}
