package dev.sunriser.bilidownloader.api;

import dev.sunriser.bilidownloader.download.DownloadService;
import dev.sunriser.bilidownloader.model.DownloadDtos.DownloadRequest;
import dev.sunriser.bilidownloader.model.DownloadDtos.DownloadProgress;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

@RestController
@RequestMapping("/api")
public class DownloadController {
    private final DownloadService downloadService;

    public DownloadController(DownloadService downloadService) {
        this.downloadService = downloadService;
    }

    @PostMapping("/download")
    public void download(@Valid @RequestBody DownloadRequest request, HttpServletResponse response) throws IOException, InterruptedException {
        downloadService.download(request, response);
    }

    @GetMapping("/download/progress/{jobId}")
    public DownloadProgress progress(@PathVariable String jobId) {
        return downloadService.progress(jobId);
    }

    @PostMapping("/download/cancel/{jobId}")
    public DownloadProgress cancel(@PathVariable String jobId) {
        return downloadService.cancel(jobId);
    }
}
