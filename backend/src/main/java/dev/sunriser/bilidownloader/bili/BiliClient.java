package dev.sunriser.bilidownloader.bili;

import com.fasterxml.jackson.databind.JsonNode;
import dev.sunriser.bilidownloader.api.ApiException;
import dev.sunriser.bilidownloader.config.BiliProperties;
import dev.sunriser.bilidownloader.wbi.WbiService;
import dev.sunriser.bilidownloader.wbi.WbiSigner;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class BiliClient {
    private final RestClient restClient;
    private final BiliProperties properties;
    private final WbiService wbiService;

    public BiliClient(RestClient restClient, BiliProperties properties, WbiService wbiService) {
        this.restClient = restClient;
        this.properties = properties;
        this.wbiService = wbiService;
    }

    public JsonNode nav(String sessdata) {
        return get("https://api.bilibili.com/x/web-interface/nav", Map.of(), sessdata, false);
    }

    public JsonNode ugcView(String sessdata, String bvid, Long aid) {
        Map<String, Object> params = new LinkedHashMap<>();
        if (bvid != null && !bvid.isBlank()) {
            params.put("bvid", bvid);
        } else {
            params.put("aid", aid);
        }
        return get("https://api.bilibili.com/x/web-interface/wbi/view", params, sessdata, true);
    }

    public JsonNode ugcPlayUrl(String sessdata, String bvid, Long aid, long cid, Integer qn, Integer fnval) {
        Map<String, Object> params = playParams(cid, qn, fnval);
        if (bvid != null && !bvid.isBlank()) {
            params.put("bvid", bvid);
        } else {
            params.put("avid", aid);
        }
        return get("https://api.bilibili.com/x/player/wbi/playurl", params, sessdata, true);
    }

    public JsonNode pgcSeasonByEp(String sessdata, long epId) {
        return get("https://api.bilibili.com/pgc/view/web/season", Map.of("ep_id", epId), sessdata, false);
    }

    public JsonNode pgcSeasonBySeason(String sessdata, long seasonId) {
        return get("https://api.bilibili.com/pgc/view/web/season", Map.of("season_id", seasonId), sessdata, false);
    }

    public JsonNode pgcPlayUrl(String sessdata, long epId, long cid, Long aid, String bvid, Integer qn, Integer fnval) {
        Map<String, Object> params = playParams(cid, qn, fnval);
        params.put("ep_id", epId);
        if (aid != null && aid > 0) {
            params.put("avid", aid);
        }
        if (bvid != null && !bvid.isBlank()) {
            params.put("bvid", bvid);
        }
        params.put("from_client", "BROWSER");
        params.put("drm_tech_type", 2);
        return get("https://api.bilibili.com/pgc/player/web/playurl", params, sessdata, false);
    }

    private Map<String, Object> playParams(long cid, Integer qn, Integer fnval) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("cid", cid);
        params.put("qn", qn == null ? 80 : qn);
        params.put("fnver", 0);
        params.put("fnval", fnval == null ? 4048 : fnval);
        params.put("fourk", 1);
        params.put("otype", "json");
        params.put("platform", "pc");
        return params;
    }

    private JsonNode get(String baseUrl, Map<String, ?> params, String sessdata, boolean wbi) {
        Map<String, ?> finalParams = wbi ? wbiService.sign(params, sessdata) : params;
        String query = finalParams.isEmpty() ? "" : "?" + WbiSigner.toQuery(finalParams);
        JsonNode json = restClient.get()
                .uri(URI.create(baseUrl + query))
                .header(HttpHeaders.COOKIE, CredentialUtils.cookieHeader(sessdata))
                .header(HttpHeaders.USER_AGENT, properties.userAgent())
                .header(HttpHeaders.REFERER, properties.referer())
                .retrieve()
                .body(JsonNode.class);

        int code = json == null ? -1 : json.path("code").asInt(0);
        if (code != 0) {
            String message = json == null ? "Bilibili 接口无响应" : json.path("message").asText("Bilibili 接口请求失败");
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Bilibili 返回错误 " + code + "：" + message);
        }
        return json;
    }
}
