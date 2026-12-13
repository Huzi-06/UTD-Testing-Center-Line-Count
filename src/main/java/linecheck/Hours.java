package linecheck;

import java.time.*;

// Source: Testing Center page, Fall 2026 hours. CHECK the Spring 2027 schedule and update this file.
final class Hours {
    static final ZoneId ZONE = ZoneId.of("America/Chicago");

    static boolean isOpen(ZonedDateTime now) 
    {
        LocalDate day = now.toLocalDate();
        LocalTime time = now.toLocalTime();

        // break between fall and spring (includes MLK Day, Jan 18)
        if (!day.isBefore(LocalDate.of(2026, 12, 17)) && !day.isAfter(LocalDate.of(2027, 1, 18))) 
        {
            return false;
        }
        // finals: extended hours on Dec 16
        if (day.equals(LocalDate.of(2026, 12, 16)))
        {
            return between(time, "08:30", "21:00");
        }

        return switch (day.getDayOfWeek()) 
        {
            case MONDAY, TUESDAY, THURSDAY, FRIDAY -> between(time, "08:30", "21:00");
            case WEDNESDAY -> between(time, "15:00", "21:00");
            case SATURDAY -> between(time, "09:00", "13:00");
            case SUNDAY -> false;
        };
    }

    private static boolean between(LocalTime t, String open, String close) {
        return !t.isBefore(LocalTime.parse(open)) && t.isBefore(LocalTime.parse(close));
    }
}
