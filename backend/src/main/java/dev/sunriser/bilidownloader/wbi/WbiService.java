package dev.sunriser.bilidownloader.wbi;

import com.fasterxml.jackson.databind.JsonNode;
import dev.sunriser.bilidownloader.api.ApiException;
import dev.sunriser.bilidownloader.bili.CredentialUtils;
import dev.sunriser.bilidownloader.config.BiliProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.Map;

@Service
public class WbiService {
    private final RestClient restClient;
    private final BiliProperties properties;
    private volatile LocalDate cachedDate;
    private volatile Keys cachedKeys;

    public WbiService(RestClient restClient, BiliProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    public Map<String, String> sign(Map<String, ?> params, String sessdata) {
        Keys keys = keys(sessdata);
        return WbiSigner.sign(params, keys.imgKey(), keys.subKey());
    }

    public synchronized Keys keys(String sessdata) {
        LocalDate today = LocalDate.now();
        if (cachedKeys != null && today.equals(cachedDate)) {
            return cachedKeys;
        }

        JsonNode json = restClient.get()
                .uri("https://api.bilibili.com/x/web-interface/nav")
                .header(HttpHeaders.COOKIE, CredentialUtils.cookieHeader(sessdata))
                .header(HttpHeaders.USER_AGENT, properties.userAgent())
                .header(HttpHeaders.REFERER, properties.referer())
                .retrieve()
                .body(JsonNode.class);

        JsonNode wbi = json == null ? null : json.path("data").path("wbi_img");
        String imgUrl = wbi == null ? "" : wbi.path("img_url").asText("");
        String subUrl = wbi == null ? "" : wbi.path("sub_url").asText("");
        if (imgUrl.isBlank() || subUrl.isBlank()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "获取 WBI 口令失败");
        }

        cachedKeys = new Keys(fileStem(imgUrl), fileStem(subUrl));
        cachedDate = today;
        return cachedKeys;
    }

    private String fileStem(String url) {
        String name = url.substring(url.lastIndexOf('/') + 1);
        int dot = name.indexOf('.');
        return dot >= 0 ? name.substring(0, dot) : name;
    }

    public record Keys(String imgKey, String subKey) {
    }
}
