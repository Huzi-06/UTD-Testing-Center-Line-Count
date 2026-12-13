package linecheck;

import java.time.Duration;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
public class LineController {
    private static final Set<String> SIZES = Set.of("none", "under20", "20to50", "over50");
    private static final long FRESH = Duration.ofMinutes(20).toMillis();
    private static final long COOLDOWN = Duration.ofMinutes(2).toMillis();

    private final Map<String, Long> lastByUser = new HashMap<>();
    private String latestSize;
    private long latestAt;

    record Report(String size) {}

    @GetMapping("/status")
    public synchronized Map<String, Object> status() {
        long age = System.currentTimeMillis() - latestAt;
        if (latestSize == null || age > FRESH) {
            return Collections.singletonMap("size", null);
        }
        return Map.of("size", latestSize, "minutes_ago", age / 60_000);
    }

    @PostMapping("/report")
    public synchronized ResponseEntity<Void> report(
            @RequestBody Report report,
            @CookieValue(name = "who", required = false) String who) {
        if (report.size() == null || !SIZES.contains(report.size())) {
            return ResponseEntity.badRequest().build();
        }
        if (who == null) who = UUID.randomUUID().toString();

        long now = System.currentTimeMillis();
        if (now - lastByUser.getOrDefault(who, 0L) < COOLDOWN) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        lastByUser.put(who, now);
        latestSize = report.size();
        latestAt = now;

        ResponseCookie cookie = ResponseCookie.from("who", who)
                .maxAge(Duration.ofDays(365)).path("/").httpOnly(true).sameSite("Lax").build();
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.toString()).build();
    }
}
