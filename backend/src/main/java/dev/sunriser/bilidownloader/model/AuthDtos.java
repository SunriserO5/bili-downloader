package dev.sunriser.bilidownloader.model;

import jakarta.validation.constraints.NotBlank;

public final class AuthDtos {
    private AuthDtos() {
    }

    public record AuthCheckRequest(@NotBlank String sessdata) {
    }

    public record AuthCheckResponse(
            boolean login,
            String uname,
            long mid,
            int vipStatus,
            int vipType,
            String vipLabel
    ) {
    }
}
