package linecheck;

import java.time.Duration;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
public class LineController {
    private static final Set<String> SIZES = Set.of("none", "under20", "20to50", "over50");
    private static final long FRESH = Duration.ofMinutes(20).toMillis();
    private static final long COOLDOWN = Duration.ofSeconds(15).toMillis();

    record Report(String size) {}
    record Entry(String size, long at) {}

    // one entry per browser: a new report replaces that person's old one
    private final Map<String, Entry> reports = new HashMap<>();
    private final Clock clock;
    private LocalDate reportDay;

    public LineController() {
        this(Clock.systemUTC());
    }

    LineController(Clock clock) {
        this.clock = clock;
    }

    private ZonedDateTime currentTime() {
        return ZonedDateTime.now(clock.withZone(Hours.ZONE));
    }

    private void resetIfNeeded(ZonedDateTime now) {
        if (!now.toLocalDate().equals(reportDay) || !Hours.isOpen(now)) {
            reports.clear();
            reportDay = now.toLocalDate();
        }
    }

    @GetMapping("/status")
    public synchronized Map<String, Object> status() {
        ZonedDateTime current = currentTime();
        resetIfNeeded(current);
        long now = current.toInstant().toEpochMilli();
        reports.values().removeIf(e -> now - e.at() > FRESH);

        Map<String, Integer> counts = new HashMap<>();
        Map<String, Long> newest = new HashMap<>();
        for (Entry e : reports.values()) {
            counts.merge(e.size(), 1, Integer::sum);
            newest.merge(e.size(), e.at(), Math::max);
        }

        // most reports wins; a tie goes to the more recent one
        String best = null;
        for (String size : counts.keySet()) {
            if (best == null || counts.get(size) > counts.get(best)
                    || (counts.get(size).equals(counts.get(best)) && newest.get(size) > newest.get(best))) {
                best = size;
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("size", best);
        result.put("counts", counts);
        result.put("total", reports.size());
        result.put("open", Hours.isOpen(current));
        result.put("today_hours", Hours.display(current.toLocalDate()));
        if (!Hours.isOpen(current)) result.put("next_opening", Hours.nextOpeningDisplay(current));
        if (best != null) result.put("minutes_ago", (now - newest.get(best)) / 60_000);
        return result;
    }

    @PostMapping("/report")
    public synchronized ResponseEntity<Void> report(
            @RequestBody Report report,
            @CookieValue(name = "who", required = false) String who) {
        ZonedDateTime current = currentTime();
        resetIfNeeded(current);
        if (!Hours.isOpen(current)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (report.size() == null || !SIZES.contains(report.size())) {
            return ResponseEntity.badRequest().build();
        }
        if (who == null) who = UUID.randomUUID().toString();

        long now = current.toInstant().toEpochMilli();
        Entry last = reports.get(who);
        if (last != null && now - last.at() < COOLDOWN) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        reports.put(who, new Entry(report.size(), now));

        ResponseCookie cookie = ResponseCookie.from("who", who)
                .maxAge(Duration.ofDays(365)).path("/").httpOnly(true).sameSite("Lax").build();
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.toString()).build();
    }
}
