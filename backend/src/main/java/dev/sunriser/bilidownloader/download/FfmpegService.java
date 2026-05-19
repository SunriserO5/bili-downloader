package dev.sunriser.bilidownloader.download;

import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

@Service
public class FfmpegService {
    private final boolean available;

    public FfmpegService() {
        this.available = detect();
    }

    public boolean available() {
        return available;
    }

    public void merge(Path video, Path audio, Path output) throws IOException, InterruptedException {
        List<String> command = List.of(
                "ffmpeg",
                "-y",
                "-i", video.toString(),
                "-i", audio.toString(),
                "-c", "copy",
                "-movflags", "+faststart",
                output.toString()
        );
        Process process = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .start();
        int code = process.waitFor();
        if (code != 0) {
            throw new IOException("ffmpeg 合并失败，退出码 " + code);
        }
    }

    private boolean detect() {
        try {
            Process process = new ProcessBuilder("ffmpeg", "-version")
                    .redirectErrorStream(true)
                    .start();
            return process.waitFor() == 0;
        } catch (Exception ignored) {
            return false;
        }
    }
}
