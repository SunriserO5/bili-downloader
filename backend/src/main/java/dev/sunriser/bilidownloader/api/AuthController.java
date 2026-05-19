package dev.sunriser.bilidownloader.api;

import com.fasterxml.jackson.databind.JsonNode;
import dev.sunriser.bilidownloader.bili.BiliClient;
import dev.sunriser.bilidownloader.bili.Jsons;
import dev.sunriser.bilidownloader.model.AuthDtos.AuthCheckRequest;
import dev.sunriser.bilidownloader.model.AuthDtos.AuthCheckResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final BiliClient biliClient;

    public AuthController(BiliClient biliClient) {
        this.biliClient = biliClient;
    }

    @PostMapping("/check")
    public AuthCheckResponse check(@Valid @RequestBody AuthCheckRequest request) {
        JsonNode data = Jsons.payload(biliClient.nav(request.sessdata()));
        return new AuthCheckResponse(
                data.path("isLogin").asBoolean(false),
                data.path("uname").asText(""),
                data.path("mid").asLong(0),
                data.path("vipStatus").asInt(0),
                data.path("vipType").asInt(0),
                data.path("vip_label").path("text").asText("")
        );
    }
}
