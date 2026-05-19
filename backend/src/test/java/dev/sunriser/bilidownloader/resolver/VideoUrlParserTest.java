package dev.sunriser.bilidownloader.resolver;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VideoUrlParserTest {
    @Test
    void parsesBv() {
        var token = VideoUrlParser.parse("https://www.bilibili.com/video/BV1xx411c7mD/");
        assertEquals(VideoUrlParser.VideoKind.UGC, token.kind());
        assertEquals("BV1xx411c7mD", token.bvid());
    }

    @Test
    void parsesAv() {
        var token = VideoUrlParser.parse("https://www.bilibili.com/video/av170001");
        assertEquals(170001L, token.aid());
    }

    @Test
    void parsesEp() {
        var token = VideoUrlParser.parse("https://www.bilibili.com/bangumi/play/ep123456");
        assertEquals(VideoUrlParser.VideoKind.PGC, token.kind());
        assertEquals(123456L, token.epId());
    }

    @Test
    void parsesSeason() {
        var token = VideoUrlParser.parse("https://www.bilibili.com/bangumi/play/ss98765");
        assertEquals(98765L, token.seasonId());
    }
}
