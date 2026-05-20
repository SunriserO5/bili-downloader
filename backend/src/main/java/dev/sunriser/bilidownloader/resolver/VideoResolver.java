package dev.sunriser.bilidownloader.resolver;

import com.fasterxml.jackson.databind.JsonNode;
import dev.sunriser.bilidownloader.api.ApiException;
import dev.sunriser.bilidownloader.bili.BiliClient;
import dev.sunriser.bilidownloader.bili.Jsons;
import dev.sunriser.bilidownloader.model.VideoDtos.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class VideoResolver {
    private final BiliClient biliClient;

    public VideoResolver(BiliClient biliClient) {
        this.biliClient = biliClient;
    }

    public ParsedVideoResponse parse(String url, String sessdata) {
        var token = VideoUrlParser.parse(url);
        if (token.kind() == VideoUrlParser.VideoKind.PGC) {
            return parsePgc(token, sessdata);
        }
        return parseUgc(token, sessdata);
    }

    public StreamsResponse streams(StreamRequest request) {
        var token = VideoUrlParser.parse(request.url());
        JsonNode root;
        if (token.kind() == VideoUrlParser.VideoKind.PGC || request.epId() != null) {
            long epId = required(request.epId() == null ? token.epId() : request.epId(), "缺少 ep_id");
            long cid = required(request.cid(), "缺少 cid");
            root = biliClient.pgcPlayUrl(request.sessdata(), epId, cid, request.aid(), request.bvid(), request.qn(), request.fnval());
        } else {
            long cid = required(request.cid(), "缺少 cid");
            String bvid = request.bvid() == null ? token.bvid() : request.bvid();
            Long aid = request.aid() == null ? token.aid() : request.aid();
            root = biliClient.ugcPlayUrl(request.sessdata(), bvid, aid, cid, request.qn(), request.fnval());
        }
        return toStreams(token.kind().name(), Jsons.payload(root));
    }

    private ParsedVideoResponse parseUgc(VideoUrlParser.Token token, String sessdata) {
        JsonNode data = Jsons.payload(biliClient.ugcView(sessdata, token.bvid(), token.aid()));
        List<VideoItem> items = new ArrayList<>();
        for (JsonNode page : data.path("pages")) {
            long cid = page.path("cid").asLong();
            int index = page.path("page").asInt(items.size() + 1);
            items.add(new VideoItem(
                    cid,
                    cid,
                    data.path("aid").asLong(),
                    data.path("bvid").asText(null),
                    null,
                    index,
                    page.path("part").asText("P" + index),
                    page.path("duration").asLong(0)
            ));
        }
        Long defaultItemId = items.isEmpty() ? null : items.getFirst().itemId();
        return new ParsedVideoResponse(
                "UGC",
                data.path("title").asText(""),
                data.path("pic").asText(""),
                data.path("bvid").asText(null),
                data.path("aid").asLong(),
                null,
                defaultItemId,
                items
        );
    }

    private ParsedVideoResponse parsePgc(VideoUrlParser.Token token, String sessdata) {
        JsonNode root = token.epId() != null
                ? biliClient.pgcSeasonByEp(sessdata, token.epId())
                : biliClient.pgcSeasonBySeason(sessdata, token.seasonId());
        JsonNode data = Jsons.payload(root);
        List<VideoItem> items = new ArrayList<>();
        for (JsonNode episode : data.path("episodes")) {
            long epId = episode.path("id").asLong(episode.path("ep_id").asLong());
            long cid = episode.path("cid").asLong();
            int index = episode.path("index").asInt(items.size() + 1);
            String title = episode.path("long_title").asText("");
            if (title.isBlank()) {
                title = episode.path("title").asText("第 " + index + " 集");
            }
            items.add(new VideoItem(
                    epId,
                    cid,
                    Jsons.longOrNullAsZero(episode.path("aid")) == 0 ? null : episode.path("aid").asLong(),
                    episode.path("bvid").asText(null),
                    epId,
                    index,
                    title,
                    episode.path("duration").asLong(0)
            ));
        }
        Long defaultItemId = chooseDefaultEpisode(items, token.epId());
        return new ParsedVideoResponse(
                "PGC",
                firstText(data, "title", "season_title"),
                firstText(data, "cover"),
                null,
                null,
                data.path("season_id").isMissingNode() ? token.seasonId() : data.path("season_id").asLong(),
                defaultItemId,
                items
        );
    }

    private Long chooseDefaultEpisode(List<VideoItem> items, Long epId) {
        if (items.isEmpty()) {
            return null;
        }
        if (epId != null) {
            return items.stream().filter(item -> epId.equals(item.epId())).findFirst().map(VideoItem::itemId).orElse(items.getFirst().itemId());
        }
        return items.getFirst().itemId();
    }

    private StreamsResponse toStreams(String type, JsonNode data) {
        List<FormatOption> formats = new ArrayList<>();
        for (JsonNode format : data.path("support_formats")) {
            formats.add(new FormatOption(
                    format.path("quality").asInt(),
                    format.path("format").asText(""),
                    format.path("new_description").asText(format.path("description").asText("")),
                    format.path("display_desc").asText(""),
                    format.path("superscript").asText("")
            ));
        }

        List<MediaStream> direct = new ArrayList<>();
        for (JsonNode durl : data.path("durl")) {
            direct.add(new MediaStream(
                    "direct-" + durl.path("order").asInt(direct.size() + 1),
                    "direct",
                    "单流 " + data.path("quality").asInt(),
                    data.path("quality").asInt(),
                    null,
                    null,
                    null,
                    data.path("video_codecid").asText(""),
                    data.path("format").asText(""),
                    null,
                    durl.path("size").isMissingNode() ? null : durl.path("size").asLong(),
                    durl.path("url").asText(""),
                    strings(durl.path("backup_url"))
            ));
        }
        direct.sort(streamComparator());

        List<MediaStream> videos = new ArrayList<>();
        for (JsonNode video : data.path("dash").path("video")) {
            videos.add(media("video", video, videos.size()));
        }
        videos.sort(streamComparator());
        List<MediaStream> audios = new ArrayList<>();
        JsonNode audioNode = data.path("dash").path("audio");
        if (audioNode.isArray()) {
            for (JsonNode audio : audioNode) {
                audios.add(media("audio", audio, audios.size()));
            }
        }
        audios.sort(streamComparator());

        return new StreamsResponse(type, !videos.isEmpty() && !audios.isEmpty(), formats, videos, audios, direct);
    }

    private Comparator<MediaStream> streamComparator() {
        return Comparator
                .comparingInt((MediaStream stream) -> value(stream.quality())).reversed()
                .thenComparing(Comparator.comparingInt((MediaStream stream) -> value(stream.height())).reversed())
                .thenComparing(Comparator.comparingLong((MediaStream stream) -> value(stream.bandwidth())).reversed());
    }

    private int value(Integer value) {
        return value == null ? 0 : value;
    }

    private long value(Long value) {
        return value == null ? 0 : value;
    }

    private MediaStream media(String kind, JsonNode node, int index) {
        int id = node.path("id").asInt();
        String label = kind.equals("video")
                ? node.path("height").asText("") + "P " + node.path("codecs").asText("")
                : audioLabel(id);
        return new MediaStream(
                kind + "-" + index + "-" + id,
                kind,
                label,
                id,
                node.path("width").isMissingNode() ? null : node.path("width").asInt(),
                node.path("height").isMissingNode() ? null : node.path("height").asInt(),
                firstText(node, "frameRate", "frame_rate"),
                node.path("codecs").asText(""),
                firstText(node, "mimeType", "mime_type"),
                node.path("bandwidth").isMissingNode() ? null : node.path("bandwidth").asLong(),
                null,
                firstText(node, "baseUrl", "base_url"),
                !node.path("backupUrl").isMissingNode() ? strings(node.path("backupUrl")) : strings(node.path("backup_url"))
        );
    }

    private String audioLabel(int id) {
        return switch (id) {
            case 30216 -> "64K";
            case 30232 -> "132K";
            case 30280 -> "192K";
            case 30250 -> "杜比全景声";
            case 30251 -> "Hi-Res 无损";
            default -> "音频 " + id;
        };
    }

    private List<String> strings(JsonNode node) {
        List<String> values = new ArrayList<>();
        if (node != null && node.isArray()) {
            for (JsonNode item : node) {
                values.add(item.asText());
            }
        }
        return values;
    }

    private String firstText(JsonNode node, String... names) {
        for (String name : names) {
            String value = Jsons.text(node.path(name), "");
            if (!value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    private long required(Long value, String message) {
        if (value == null || value <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, message);
        }
        return value;
    }
}
