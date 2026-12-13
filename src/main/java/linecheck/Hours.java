package linecheck;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

// Source: https://teachinginnovation.utdallas.edu/students/testing/
// CHECK the Spring 2027 schedule and update this file.
final class Hours {
    static final ZoneId ZONE = ZoneId.of("America/Chicago");
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("h:mm a", Locale.US);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE", Locale.US);
    private static final DateTimeFormatter DATED_DAY = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.US);

    record Window(LocalTime opens, LocalTime closes) {}

    static Window window(LocalDate day) {
        // Published Fall 2026 schedule and exceptions.
        if (!day.isBefore(LocalDate.of(2026, 8, 24)) && !day.isAfter(LocalDate.of(2026, 9, 13))) {
            if (day.equals(LocalDate.of(2026, 9, 7))) return null;
            return switch (day.getDayOfWeek()) {
                case MONDAY, TUESDAY, THURSDAY, FRIDAY -> new Window(LocalTime.of(8, 30), LocalTime.of(17, 30));
                case WEDNESDAY -> new Window(LocalTime.of(13, 0), LocalTime.of(17, 30));
                case SATURDAY, SUNDAY -> null;
            };
        }
        if (!day.isBefore(LocalDate.of(2026, 11, 23)) && !day.isAfter(LocalDate.of(2026, 11, 29))) {
            return null;
        }
        // break between fall and spring (includes MLK Day, Jan 18)
        if (!day.isBefore(LocalDate.of(2026, 12, 17)) && !day.isAfter(LocalDate.of(2027, 1, 18))) {
            return null;
        }
        if (day.equals(LocalDate.of(2026, 10, 7)) || day.equals(LocalDate.of(2026, 10, 14))
                || day.equals(LocalDate.of(2026, 12, 9)) || day.equals(LocalDate.of(2026, 12, 16))) {
            return new Window(LocalTime.of(8, 30), LocalTime.of(21, 0));
        }
        if (day.equals(LocalDate.of(2026, 10, 10)) || day.equals(LocalDate.of(2026, 12, 5))
                || day.equals(LocalDate.of(2026, 12, 12))) {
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

    static String nextOpeningDisplay(ZonedDateTime current) {
        ZonedDateTime now = current.withZoneSameInstant(ZONE);
        for (int daysAhead = 0; daysAhead <= 370; daysAhead++) {
            LocalDate day = now.toLocalDate().plusDays(daysAhead);
            Window hours = window(day);
            if (hours == null) continue;
            ZonedDateTime opening = day.atTime(hours.opens()).atZone(ZONE);
            if (!opening.isAfter(now)) continue;

            String when = daysAhead == 0 ? "today" :
                    day.format(daysAhead <= 7 ? DAY : DATED_DAY);
            return "Opens " + when + " at " + hours.opens().format(DISPLAY) + " CT";
        }
        return "Check the official Testing Center hours for the next opening";
    }
}
