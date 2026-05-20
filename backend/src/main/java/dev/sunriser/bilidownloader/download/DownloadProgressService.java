package dev.sunriser.bilidownloader.download;

import dev.sunriser.bilidownloader.model.DownloadDtos.DownloadProgress;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class DownloadProgressService {
    private final Map<String, DownloadProgress> progress = new ConcurrentHashMap<>();

    public void start(String jobId, String stage, long total) {
        if (blank(jobId)) {
            return;
        }
        if (isCanceled(jobId)) {
            return;
        }
        progress.put(jobId, new DownloadProgress(jobId, stage, 0, Math.max(total, 0), true, false, false));
    }

    public void stage(String jobId, String stage) {
        if (blank(jobId)) {
            return;
        }
        DownloadProgress current = snapshot(jobId);
        if (current.canceled()) {
            return;
        }
        progress.put(jobId, new DownloadProgress(jobId, stage, 0, 0, true, false, false));
        if (current.complete()) {
            progress.put(jobId, current);
        }
    }

    public void received(String jobId, long received) {
        if (blank(jobId)) {
            return;
        }
        DownloadProgress current = snapshot(jobId);
        if (current.canceled()) {
            return;
        }
        progress.put(jobId, new DownloadProgress(
                jobId,
                current.stage(),
                Math.max(received, 0),
                current.total(),
                true,
                false,
                false
        ));
    }

    public void complete(String jobId, String stage) {
        if (blank(jobId)) {
            return;
        }
        DownloadProgress current = snapshot(jobId);
        if (current.canceled()) {
            return;
        }
        progress.put(jobId, new DownloadProgress(
                jobId,
                stage,
                current.total() > 0 ? current.total() : current.received(),
                current.total() > 0 ? current.total() : current.received(),
                false,
                true,
                false
        ));
    }

    public void cancel(String jobId) {
        if (blank(jobId)) {
            return;
        }
        DownloadProgress current = snapshot(jobId);
        progress.put(jobId, new DownloadProgress(
                jobId,
                "已取消",
                current.received(),
                current.total(),
                false,
                false,
                true
        ));
    }

    public boolean isCanceled(String jobId) {
        return !blank(jobId) && snapshot(jobId).canceled();
    }

    public DownloadProgress snapshot(String jobId) {
        if (blank(jobId)) {
            return new DownloadProgress("", "", 0, 0, false, false, false);
        }
        return progress.getOrDefault(jobId, new DownloadProgress(jobId, "", 0, 0, false, false, false));
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
