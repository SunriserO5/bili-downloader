package dev.sunriser.bilidownloader.download;

import dev.sunriser.bilidownloader.api.ApiException;
import dev.sunriser.bilidownloader.bili.CredentialUtils;
import dev.sunriser.bilidownloader.config.BiliProperties;
import dev.sunriser.bilidownloader.model.DownloadDtos.DownloadRequest;
import dev.sunriser.bilidownloader.model.DownloadDtos.DownloadProgress;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

@Service
public class DownloadService {
    private final BiliProperties properties;
    private final FfmpegService ffmpegService;
    private final DownloadProgressService progressService;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    public DownloadService(BiliProperties properties, FfmpegService ffmpegService, DownloadProgressService progressService) {
        this.properties = properties;
        this.ffmpegService = ffmpegService;
        this.progressService = progressService;
    }

    public void download(DownloadRequest request, HttpServletResponse response) throws IOException, InterruptedException {
        validateBiliVideoUrl(request.videoUrl());
        if (request.audioUrl() != null && !request.audioUrl().isBlank()) {
            validateBiliVideoUrl(request.audioUrl());
            mergeAndSend(request, response);
            return;
        }
        proxySingle(request, response);
    }

    public DownloadProgress progress(String jobId) {
        return progressService.snapshot(jobId);
    }

    public DownloadProgress cancel(String jobId) {
        progressService.cancel(jobId);
        return progressService.snapshot(jobId);
    }

    private void proxySingle(DownloadRequest request, HttpServletResponse response) throws IOException, InterruptedException {
        HttpResponse<InputStream> remote = send(request.videoUrl(), request.sessdata());
        ensureSuccess(remote.statusCode());
        long total = contentLength(remote);
        progressService.start(request.jobId(), "代理下载视频流", total);
        response.setStatus(HttpStatus.OK.value());
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, contentDisposition(filename(request.filename())));
        response.setContentType(remote.headers().firstValue("content-type").orElse("application/octet-stream"));
        remote.headers().firstValue("content-length").ifPresent(length -> response.setHeader(HttpHeaders.CONTENT_LENGTH, length));
        try (InputStream body = remote.body()) {
            copyWithProgress(body, response.getOutputStream(), request.jobId());
            progressService.complete(request.jobId(), "下载完成");
        }
    }

    private void mergeAndSend(DownloadRequest request, HttpServletResponse response) throws IOException, InterruptedException {
        if (!ffmpegService.available()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "当前环境未安装 ffmpeg，无法合并 DASH 音视频");
        }
        Path dir = Path.of(properties.tempDir(), UUID.randomUUID().toString());
        Files.createDirectories(dir);
        Path video = dir.resolve("video.m4s");
        Path audio = dir.resolve("audio.m4s");
        Path output = dir.resolve("output.mp4");
        String downloadName = filename(request.filename());
        try {
            downloadToFile(request.videoUrl(), request.sessdata(), video, request.jobId(), "后端正在下载视频流");
            downloadToFile(request.audioUrl(), request.sessdata(), audio, request.jobId(), "后端正在下载音频流");
            progressService.stage(request.jobId(), "ffmpeg 正在合并音视频");
            ffmpegService.merge(video, audio, output, () -> progressService.isCanceled(request.jobId()));
            progressService.stage(request.jobId(), "正在回传 MP4 文件");
            response.setStatus(HttpStatus.OK.value());
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION, contentDisposition(downloadName));
            response.setContentType("video/mp4");
            response.setHeader(HttpHeaders.CONTENT_LENGTH, String.valueOf(Files.size(output)));
            progressService.start(request.jobId(), "正在回传 MP4 文件", Files.size(output));
            try (InputStream body = Files.newInputStream(output)) {
                copyWithProgress(body, response.getOutputStream(), request.jobId());
            }
            progressService.complete(request.jobId(), "下载完成");
        } finally {
            deleteQuietly(output);
            deleteQuietly(audio);
            deleteQuietly(video);
            deleteQuietly(dir);
        }
    }

    private void downloadToFile(String url, String sessdata, Path path, String jobId, String stage) throws IOException, InterruptedException {
        HttpResponse<InputStream> remote = send(url, sessdata);
        ensureSuccess(remote.statusCode());
        progressService.start(jobId, stage, contentLength(remote));
        try (InputStream body = remote.body(); OutputStream output = Files.newOutputStream(path)) {
            copyWithProgress(body, output, jobId);
        }
    }

    private HttpResponse<InputStream> send(String url, String sessdata) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(20))
                .header(HttpHeaders.USER_AGENT, properties.userAgent())
                .header(HttpHeaders.REFERER, properties.referer())
                .header(HttpHeaders.COOKIE, CredentialUtils.cookieHeader(sessdata))
                .GET()
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
    }

    private void ensureSuccess(int statusCode) {
        if (statusCode < 200 || statusCode >= 300) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "下载上游视频流失败，HTTP " + statusCode);
        }
    }

    private long copyWithProgress(InputStream input, OutputStream output, String jobId) throws IOException {
        byte[] buffer = new byte[1024 * 128];
        long copied = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (progressService.isCanceled(jobId)) {
                throw new IOException("下载已取消");
            }
            output.write(buffer, 0, read);
            copied += read;
            progressService.received(jobId, copied);
        }
        output.flush();
        return copied;
    }

    private long contentLength(HttpResponse<?> response) {
        return response.headers()
                .firstValue(HttpHeaders.CONTENT_LENGTH)
                .flatMap(value -> {
                    try {
                        return java.util.Optional.of(Long.parseLong(value));
                    } catch (NumberFormatException ignored) {
                        return java.util.Optional.empty();
                    }
                })
                .orElse(0L);
    }

    private void validateBiliVideoUrl(String url) {
        URI uri = URI.create(url);
        String host = uri.getHost() == null ? "" : uri.getHost();
        if (!host.endsWith(".bilivideo.com") && !host.equals("upos-sz-mirrorcos.bilivideo.com")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "只允许代理 Bilibili 视频流地址");
        }
    }

    private String filename(String raw) {
        String name = raw == null || raw.isBlank() ? "download.mp4" : raw;
        name = name.replaceAll("[\\\\/:*?\"<>|]", "_");
        if (!name.toLowerCase().endsWith(".mp4")) {
            name += ".mp4";
        }
        return name;
    }

    private String contentDisposition(String name) {
        String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8)
                .replace("+", "%20");
        return "attachment; filename=\"download.mp4\"; filename*=UTF-8''" + encoded;
    }

    private void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
        }
    }
}
