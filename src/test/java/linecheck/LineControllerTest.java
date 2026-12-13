package linecheck;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class LineControllerTest {
    private static class AdjustableClock extends Clock {
        private Instant instant;
        private final ZoneId zone;

        AdjustableClock(String instant) {
            this(Instant.parse(instant), ZoneId.of("UTC"));
        }

        private AdjustableClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        void set(String instant) {
            this.instant = Instant.parse(instant);
        }

        @Override public ZoneId getZone() { return zone; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(instant, zone); }
        @Override public Instant instant() { return instant; }
    }

    @Test
    void closesAtAssignedTimeAndClearsReportsForNextOpenDay() {
        AdjustableClock clock = new AdjustableClock("2026-12-12T22:59:00Z"); // Saturday 4:59 CT
        LineController controller = new LineController(clock);

        assertEquals(HttpStatus.OK, controller.report(new LineController.Report("under20"), "student").getStatusCode());
        assertEquals(1, controller.status().get("total"));
        assertEquals("9:00 AM–5:00 PM CT", controller.status().get("today_hours"));

        clock.set("2026-12-12T23:00:00Z"); // closing time
        assertEquals(HttpStatus.FORBIDDEN, controller.report(new LineController.Report("none"), "other").getStatusCode());
        assertEquals(false, controller.status().get("open"));
        assertEquals(0, controller.status().get("total"));
        assertEquals("Opens Monday at 8:30 AM CT", controller.status().get("next_opening"));

        clock.set("2026-12-13T18:00:00Z"); // Sunday is closed
        assertEquals("Closed today", controller.status().get("today_hours"));
        assertEquals("Opens Monday at 8:30 AM CT", controller.status().get("next_opening"));
        assertEquals(HttpStatus.FORBIDDEN, controller.report(new LineController.Report("none"), "other").getStatusCode());

        clock.set("2026-12-14T14:30:00Z"); // Monday opening time
        assertEquals(true, controller.status().get("open"));
        assertEquals(0, controller.status().get("total"));
        assertEquals(HttpStatus.OK, controller.report(new LineController.Report("none"), "student").getStatusCode());
    }

    @Test
    void respectsSpecialClosureAndWednesdayOpening() {
        AdjustableClock clock = new AdjustableClock("2026-12-16T20:59:00Z"); // Wednesday 2:59 CT
        LineController controller = new LineController(clock);
        assertEquals(true, controller.status().get("open")); // finals extension
        clock.set("2026-12-17T15:00:00Z"); // winter break
        assertEquals(false, controller.status().get("open"));
        assertEquals("Opens Tuesday, Jan 19 at 8:30 AM CT", controller.status().get("next_opening"));
        assertEquals(HttpStatus.FORBIDDEN, controller.report(new LineController.Report("none"), null).getStatusCode());

        clock.set("2027-01-20T20:59:00Z"); // regular Wednesday 2:59 CT
        assertEquals(false, controller.status().get("open"));
        assertEquals("Opens today at 3:00 PM CT", controller.status().get("next_opening"));
        clock.set("2027-01-20T21:00:00Z");
        assertEquals(true, controller.status().get("open"));
    }

    @Test
    void skipsPublishedFallClosureAndUsesExtendedSaturdayHours() {
        assertEquals("Closed today", Hours.display(java.time.LocalDate.of(2026, 11, 26)));
        assertEquals("9:00 AM–5:00 PM CT", Hours.display(java.time.LocalDate.of(2026, 10, 10)));
        assertEquals("8:30 AM–9:00 PM CT", Hours.display(java.time.LocalDate.of(2026, 12, 9)));
        assertEquals("Closed today", Hours.display(java.time.LocalDate.of(2026, 9, 7)));
    }
}
