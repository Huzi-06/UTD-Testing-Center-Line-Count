package linecheck;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

// Source: Testing Center page, Fall 2026 hours. CHECK the Spring 2027 schedule and update this file.
final class Hours {
    static final ZoneId ZONE = ZoneId.of("America/Chicago");
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("h:mm a", Locale.US);

    record Window(LocalTime opens, LocalTime closes) {}

    static Window window(LocalDate day) {
        // break between fall and spring (includes MLK Day, Jan 18)
        if (!day.isBefore(LocalDate.of(2026, 12, 17)) && !day.isAfter(LocalDate.of(2027, 1, 18))) {
            return null;
        }
        // finals: extended hours on Dec 16
        if (day.equals(LocalDate.of(2026, 12, 16))) {
            return new Window(LocalTime.of(8, 30), LocalTime.of(21, 0));
        }
        if (day.equals(LocalDate.of(2026, 12, 5)) || day.equals(LocalDate.of(2026, 12, 12))) {
            return new Window(LocalTime.of(9, 0), LocalTime.of(17, 0));
        }

        return switch (day.getDayOfWeek()) {
            case MONDAY, TUESDAY, THURSDAY, FRIDAY -> new Window(LocalTime.of(8, 30), LocalTime.of(21, 0));
            case WEDNESDAY -> new Window(LocalTime.of(15, 0), LocalTime.of(21, 0));
            case SATURDAY -> new Window(LocalTime.of(9, 0), LocalTime.of(13, 0));
            case SUNDAY -> null;
        };
    }

    static boolean isOpen(ZonedDateTime now) {
        Window hours = window(now.withZoneSameInstant(ZONE).toLocalDate());
        LocalTime time = now.withZoneSameInstant(ZONE).toLocalTime();
        return hours != null && !time.isBefore(hours.opens()) && time.isBefore(hours.closes());
    }

    static String display(LocalDate day) {
        Window hours = window(day);
        return hours == null ? "Closed today" :
                hours.opens().format(DISPLAY) + "–" + hours.closes().format(DISPLAY) + " CT";
    }
}
