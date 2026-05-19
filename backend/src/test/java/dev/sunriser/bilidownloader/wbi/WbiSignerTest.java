package dev.sunriser.bilidownloader.wbi;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WbiSignerTest {
    @Test
    void signsKnownExample() {
        Map<String, String> signed = WbiSigner.sign(
                Map.of("foo", "114", "bar", "514", "zab", "1919810"),
                "7cd084941338484aae1ad9425b84077c",
                "4932caff0ff746eab6f01bf08b70ac45",
                1702204169
        );

        assertEquals("ea1db124af3c7062474693fa704f4ff8", WbiSigner.mixinKey(
                "7cd084941338484aae1ad9425b84077c",
                "4932caff0ff746eab6f01bf08b70ac45"
        ));
        assertEquals("8f6f2b5b3d485fe1886cec6a0be8c5d4", signed.get("w_rid"));
    }
}
