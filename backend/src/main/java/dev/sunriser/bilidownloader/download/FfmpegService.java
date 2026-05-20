package dev.sunriser.bilidownloader.download;

import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

@Service
public class FfmpegService {
    private final boolean available;

    public FfmpegService() {
        this.available = detect();
    }

    public boolean available() {
        return available;
    }

    public void merge(Path video, Path audio, Path output, BooleanSupplier canceled) throws IOException, InterruptedException {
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
        while (!process.waitFor(250, TimeUnit.MILLISECONDS)) {
            if (canceled.getAsBoolean()) {
                process.destroyForcibly();
                throw new IOException("下载已取消");
            }
        }
        int code = process.exitValue();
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
