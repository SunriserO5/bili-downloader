package dev.sunriser.bilidownloader.resolver;

import dev.sunriser.bilidownloader.api.ApiException;
import org.springframework.http.HttpStatus;

import java.net.URI;
import java.util.regex.Pattern;

public final class VideoUrlParser {
    private static final Pattern BV = Pattern.compile("BV[0-9A-Za-z]{10}");
    private static final Pattern AV = Pattern.compile("(?:^|/|\\b)av(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern EP = Pattern.compile("(?:^|/|\\b)ep(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SS = Pattern.compile("(?:^|/|\\b)ss(\\d+)", Pattern.CASE_INSENSITIVE);

    private VideoUrlParser() {
    }

    public static Token parse(String input) {
        String value = input == null ? "" : input.trim();
        if (value.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "视频链接不能为空");
        }

        String query = "";
        try {
            URI uri = URI.create(value);
            query = uri.getRawQuery() == null ? "" : uri.getRawQuery();
        } catch (IllegalArgumentException ignored) {
            // Allow plain BV/av/ep/ss input.
        }

        Long epId = queryLong(query, "ep_id");
        if (epId != null) {
            return new Token(VideoKind.PGC, null, null, epId, null);
        }
        Long seasonId = queryLong(query, "season_id");
        if (seasonId != null) {
            return new Token(VideoKind.PGC, null, null, null, seasonId);
        }

        var ep = EP.matcher(value);
        if (ep.find()) {
            return new Token(VideoKind.PGC, null, null, Long.parseLong(ep.group(1)), null);
        }
        var ss = SS.matcher(value);
        if (ss.find()) {
            return new Token(VideoKind.PGC, null, null, null, Long.parseLong(ss.group(1)));
        }
        var bv = BV.matcher(value);
        if (bv.find()) {
            return new Token(VideoKind.UGC, bv.group(), null, null, null);
        }
        Long aidQuery = queryLong(query, "aid");
        if (aidQuery != null) {
            return new Token(VideoKind.UGC, null, aidQuery, null, null);
        }
        var av = AV.matcher(value);
        if (av.find()) {
            return new Token(VideoKind.UGC, null, Long.parseLong(av.group(1)), null, null);
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "无法识别视频链接，请提供 BV、av、ep 或 ss 链接");
    }

    private static Long queryLong(String query, String name) {
        if (query == null || query.isBlank()) {
            return null;
        }
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(name)) {
                try {
                    return Long.parseLong(pair.substring(eq + 1));
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    public enum VideoKind {
        UGC, PGC
    }

    public record Token(VideoKind kind, String bvid, Long aid, Long epId, Long seasonId) {
    }
}
