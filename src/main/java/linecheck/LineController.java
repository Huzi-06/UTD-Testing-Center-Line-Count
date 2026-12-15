package linecheck;

import java.time.Duration;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.springframework.http.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
public class LineController {
    private static final Set<String> SIZES = Set.of("none", "under20", "20to50", "over50");
    private static final long COOLDOWN = Duration.ofSeconds(15).toMillis();
    private static final int DAYS_IN_WEEK = 7;

    record Report(String size) {}
    record DaySummary(LocalDate day, int total, Map<String, Integer> counts, boolean upcoming) {}

    private final ReportStore reports;
    private final Clock clock;

    @Autowired
    LineController(ReportStore reports, Clock clock) {
        this.reports = reports;
        this.clock = clock;
    }

    private ZonedDateTime currentTime() {
        return ZonedDateTime.now(clock.withZone(Hours.ZONE));
    }

    private LocalDate firstRetainedDay(LocalDate today) {
        return today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    @GetMapping("/status")
    public synchronized Map<String, Object> status() {
        ZonedDateTime current = currentTime();
        LocalDate today = current.toLocalDate();
        LocalDate firstDay = firstRetainedDay(today);
        reports.deleteBefore(firstDay);
        long now = current.toInstant().toEpochMilli();
        List<ReportStore.Entry> todayReports = Hours.isOpen(current)
                ? reports.forDay(today, now) : List.of();

        Map<String, Integer> counts = new HashMap<>();
        for (ReportStore.Entry e : todayReports) {
            counts.merge(e.size(), 1, Integer::sum);
        }

        // Show the latest observation; all of today's reports remain in the counts.
        String best = todayReports.isEmpty() ? null : todayReports.getFirst().size();

        Map<String, Object> result = new HashMap<>();
        result.put("size", best);
        result.put("counts", counts);
        result.put("total", todayReports.size());
        result.put("open", Hours.isOpen(current));
        result.put("today_hours", Hours.display(today));
        Map<LocalDate, Map<String, Integer>> countsByDay = new HashMap<>();
        for (ReportStore.DayCount count : reports.countsByDay(firstDay, today)) {
            countsByDay.computeIfAbsent(count.day(), ignored -> new HashMap<>())
                    .put(count.size(), count.count());
        }
        List<DaySummary> history = new ArrayList<>();
        for (int dayOfWeek = 0; dayOfWeek < DAYS_IN_WEEK; dayOfWeek++) {
            LocalDate day = firstDay.plusDays(dayOfWeek);
            Map<String, Integer> dayCounts = countsByDay.getOrDefault(day, Map.of());
            int total = dayCounts.values().stream().mapToInt(Integer::intValue).sum();
            history.add(new DaySummary(day, total, dayCounts, day.isAfter(today)));
        }
        result.put("history", history);
        if (!Hours.isOpen(current)) result.put("next_opening", Hours.nextOpeningDisplay(current));
        if (best != null) result.put("minutes_ago", (now - todayReports.getFirst().at()) / 60_000);
        return result;
    }

    @PostMapping("/report")
    public synchronized ResponseEntity<Void> report(
            @RequestBody Report report,
            @CookieValue(name = "who", required = false) String who) {
        ZonedDateTime current = currentTime();
        reports.deleteBefore(firstRetainedDay(current.toLocalDate()));
        if (!Hours.isOpen(current)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (report.size() == null || !SIZES.contains(report.size())) {
            return ResponseEntity.badRequest().build();
        }
        try {
            if (who == null || !UUID.fromString(who).toString().equals(who)) {
                who = UUID.randomUUID().toString();
            }
        } catch (IllegalArgumentException invalidCookie) {
            who = UUID.randomUUID().toString();
        }

        long now = current.toInstant().toEpochMilli();
        Long last = reports.lastReportAt(current.toLocalDate(), who);
        if (last != null && now - last < COOLDOWN) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        reports.save(current.toLocalDate(), who, report.size(), now);

        ResponseCookie cookie = ResponseCookie.from("who", who)
                .maxAge(Duration.ofDays(365)).path("/").httpOnly(true).sameSite("Lax").build();
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.toString()).build();
    }
}
