package com.vyorasound.api;

import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.StreamExtractor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/v1")
public class StreamController {
    private static final Pattern VIDEO_ID = Pattern.compile("^[A-Za-z0-9_-]{11}$");
    private final IpRateLimiter rateLimiter = new IpRateLimiter(30, TimeUnit.MINUTES.toMillis(1));

    @GetMapping("/streams/{videoId}")
    public ResponseEntity<StreamResponse> resolve(
            @PathVariable String videoId,
            jakarta.servlet.http.HttpServletRequest request) throws Exception {
        if (!VIDEO_ID.matcher(videoId).matches()) {
            return ResponseEntity.badRequest().build();
        }
        String clientIp = request.getRemoteAddr();
        if (!rateLimiter.allow(clientIp)) {
            return ResponseEntity.status(429).build();
        }

        String watchUrl = "https://www.youtube.com/watch?v=" + videoId;
        StreamExtractor extractor = NewPipe.getService("YouTube").getStreamExtractor(watchUrl);
        extractor.fetchPage();

        AudioStream selected = extractor.getAudioStreams().stream()
                .filter(AudioStream::isUrl)
                .filter(stream -> stream.getContent() != null && stream.getContent().startsWith("https://"))
                .max(Comparator.comparingInt(AudioStream::getBitrate))
                .orElseThrow(() -> new IllegalStateException("No direct audio stream is available."));

        String artwork = extractor.getThumbnails().stream()
                .findFirst()
                .map(image -> image.getUrl())
                .orElse("");

        StreamResponse payload = new StreamResponse(
                videoId,
                selected.getContent(),
                selected.getFormat() == null ? "unknown" : selected.getFormat().getName(),
                selected.getBitrate(),
                extractor.getName(),
                extractor.getUploaderName(),
                extractor.getLength(),
                artwork
        );
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(payload);
    }

    public record StreamResponse(
            String videoId,
            String url,
            String format,
            int bitrate,
            String title,
            String artist,
            long durationSeconds,
            String artworkUrl
    ) {}
}
