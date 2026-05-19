package dev.sunriser.bilidownloader.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "bili")
public record BiliProperties(
        String userAgent,
        String referer,
        String tempDir
) {
}
