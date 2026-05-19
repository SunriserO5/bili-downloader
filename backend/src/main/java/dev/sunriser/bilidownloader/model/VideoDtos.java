package dev.sunriser.bilidownloader.model;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

public final class VideoDtos {
    private VideoDtos() {
    }

    public record ParseVideoRequest(@NotBlank String url, @NotBlank String sessdata) {
    }

    public record ParsedVideoResponse(
            String type,
            String title,
            String cover,
            String bvid,
            Long aid,
            Long seasonId,
            Long defaultItemId,
            List<VideoItem> items
    ) {
    }

    public record VideoItem(
            long itemId,
            Long cid,
            Long aid,
            String bvid,
            Long epId,
            int index,
            String title,
            long duration
    ) {
    }

    public record StreamRequest(
            @NotBlank String url,
            @NotBlank String sessdata,
            Long itemId,
            Long cid,
            Long aid,
            String bvid,
            Long epId,
            Integer qn,
            Integer fnval
    ) {
    }

    public record StreamsResponse(
            String type,
            boolean requiresMerge,
            List<FormatOption> formats,
            List<MediaStream> videoStreams,
            List<MediaStream> audioStreams,
            List<MediaStream> directStreams
    ) {
    }

    public record FormatOption(
            int quality,
            String format,
            String description,
            String display,
            String superscript
    ) {
    }

    public record MediaStream(
            String id,
            String kind,
            String label,
            Integer quality,
            Integer width,
            Integer height,
            String frameRate,
            String codecs,
            String mimeType,
            Long bandwidth,
            Long size,
            String url,
            List<String> backupUrls
    ) {
    }
}
