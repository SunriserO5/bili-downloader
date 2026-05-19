package dev.sunriser.bilidownloader.model;

import jakarta.validation.constraints.NotBlank;

public final class DownloadDtos {
    private DownloadDtos() {
    }

    public record DownloadRequest(
            @NotBlank String sessdata,
            @NotBlank String filename,
            @NotBlank String videoUrl,
            String audioUrl
    ) {
    }
}
