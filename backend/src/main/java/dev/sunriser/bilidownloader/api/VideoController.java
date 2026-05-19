package dev.sunriser.bilidownloader.api;

import dev.sunriser.bilidownloader.model.VideoDtos.ParseVideoRequest;
import dev.sunriser.bilidownloader.model.VideoDtos.ParsedVideoResponse;
import dev.sunriser.bilidownloader.model.VideoDtos.StreamRequest;
import dev.sunriser.bilidownloader.model.VideoDtos.StreamsResponse;
import dev.sunriser.bilidownloader.resolver.VideoResolver;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/videos")
public class VideoController {
    private final VideoResolver videoResolver;

    public VideoController(VideoResolver videoResolver) {
        this.videoResolver = videoResolver;
    }

    @PostMapping("/parse")
    public ParsedVideoResponse parse(@Valid @RequestBody ParseVideoRequest request) {
        return videoResolver.parse(request.url(), request.sessdata());
    }

    @PostMapping("/streams")
    public StreamsResponse streams(@Valid @RequestBody StreamRequest request) {
        return videoResolver.streams(request);
    }
}
