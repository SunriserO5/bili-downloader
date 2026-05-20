package dev.sunriser.bilidownloader.api;

import dev.sunriser.bilidownloader.config.BiliProperties;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@RestController
@RequestMapping("/api/images")
public class ImageController {
    private final BiliProperties properties;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public ImageController(BiliProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/proxy")
    public void proxy(@RequestParam String url, HttpServletResponse response) throws IOException, InterruptedException {
        URI uri = normalize(url);
        validateImageHost(uri);

        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(30))
                .header(HttpHeaders.USER_AGENT, properties.userAgent())
                .header(HttpHeaders.REFERER, properties.referer())
                .GET()
                .build();
        HttpResponse<InputStream> remote = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (remote.statusCode() < 200 || remote.statusCode() >= 300) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "加载 Bilibili 封面失败，HTTP " + remote.statusCode());
        }

        response.setStatus(HttpStatus.OK.value());
        response.setContentType(remote.headers().firstValue("content-type").orElse("image/jpeg"));
        remote.headers().firstValue("content-length").ifPresent(length -> response.setHeader(HttpHeaders.CONTENT_LENGTH, length));
        response.setHeader(HttpHeaders.CACHE_CONTROL, "public, max-age=86400");
        try (InputStream body = remote.body()) {
            body.transferTo(response.getOutputStream());
        }
    }

    private URI normalize(String url) {
        String value = url == null ? "" : url.trim();
        if (value.startsWith("//")) {
            value = "https:" + value;
        }
        URI uri = URI.create(value);
        if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "封面地址协议不支持");
        }
        return uri;
    }

    private void validateImageHost(URI uri) {
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
        if (!host.endsWith(".hdslb.com") && !host.endsWith(".biliimg.com")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "只允许代理 Bilibili 图片地址");
        }
    }
}
