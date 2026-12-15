package linecheck;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

class LineControllerTest {
    private static JdbcTemplate database() {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        return new JdbcTemplate(dataSource);
    }

    private static LineController controller(AdjustableClock clock) {
        return new LineController(new ReportStore(database()), clock);
    }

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
        LineController controller = controller(clock);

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
        LineController controller = controller(clock);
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

    @Test
    void reportsSurviveRestartAndRemainThroughSunday() {
        JdbcTemplate database = database();
        AdjustableClock clock = new AdjustableClock("2026-12-14T15:00:00Z"); // Monday 9:00 CT
        String browserId = UUID.randomUUID().toString();
        LineController first = new LineController(new ReportStore(database), clock);
        assertEquals(HttpStatus.OK, first.report(new LineController.Report("under20"), browserId).getStatusCode());

        LineController restarted = new LineController(new ReportStore(database), clock);
        assertEquals(1, restarted.status().get("total"));
        assertEquals("under20", restarted.status().get("size"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS,
                restarted.report(new LineController.Report("none"), browserId).getStatusCode());

        clock.set("2026-12-14T16:00:00Z");
        assertEquals(1, restarted.status().get("total"));
        assertEquals("under20", restarted.status().get("size"));
        assertEquals(60L, restarted.status().get("minutes_ago"));
        assertNotNull(new ReportStore(database).lastReportAt(clock.instant().atZone(Hours.ZONE).toLocalDate(), browserId));

        clock.set("2026-12-15T15:00:00Z");
        assertEquals(0, restarted.status().get("total"));
        assertNull(restarted.status().get("size"));
        @SuppressWarnings("unchecked")
        java.util.List<LineController.DaySummary> history =
                (java.util.List<LineController.DaySummary>) restarted.status().get("history");
        assertEquals(7, history.size());
        assertEquals(java.time.LocalDate.of(2026, 12, 14), history.getFirst().day());
        assertEquals(1, history.getFirst().total());
        assertEquals(1, history.getFirst().counts().get("under20"));
        assertEquals(false, history.getFirst().upcoming());
        assertEquals(java.time.LocalDate.of(2026, 12, 20), history.getLast().day());
        assertEquals(true, history.getLast().upcoming());
        assertNotNull(new ReportStore(database).lastReportAt(java.time.LocalDate.of(2026, 12, 14), browserId));

        clock.set("2026-12-20T15:00:00Z"); // Sunday of the same week
        restarted.status();
        assertNotNull(new ReportStore(database).lastReportAt(java.time.LocalDate.of(2026, 12, 14), browserId));

        clock.set("2026-12-21T15:00:00Z");
        @SuppressWarnings("unchecked")
        java.util.List<LineController.DaySummary> nextWeek =
                (java.util.List<LineController.DaySummary>) restarted.status().get("history");
        assertEquals(java.time.LocalDate.of(2026, 12, 21), nextWeek.getFirst().day());
        assertNull(new ReportStore(database).lastReportAt(java.time.LocalDate.of(2026, 12, 14), browserId));
    }

    @Test
    void historyStaysVisibleAfterClosingAndCountsEachBrowsersLatestReport() {
        AdjustableClock clock = new AdjustableClock("2026-12-14T15:00:00Z"); // Monday 9:00 CT
        LineController controller = controller(clock);
        String first = UUID.randomUUID().toString();
        String second = UUID.randomUUID().toString();
        assertEquals(HttpStatus.OK, controller.report(new LineController.Report("none"), first).getStatusCode());
        assertEquals(HttpStatus.OK, controller.report(new LineController.Report("over50"), second).getStatusCode());
        clock.set("2026-12-14T15:01:00Z");
        assertEquals(HttpStatus.OK, controller.report(new LineController.Report("under20"), first).getStatusCode());

        clock.set("2026-12-15T03:00:00Z"); // Monday 9:00 PM CT, closed
        java.util.Map<String, Object> status = controller.status();
        assertEquals(false, status.get("open"));
        assertEquals(0, status.get("total"));
        assertNull(status.get("size"));
        @SuppressWarnings("unchecked")
        java.util.List<LineController.DaySummary> history =
                (java.util.List<LineController.DaySummary>) status.get("history");
        assertEquals(java.time.LocalDate.of(2026, 12, 14), history.getFirst().day());
        assertEquals(2, history.getFirst().total());
        assertEquals(java.util.Map.of("under20", 1, "over50", 1), history.getFirst().counts());
        assertEquals(false, history.getFirst().upcoming());
        assertEquals(java.time.LocalDate.of(2026, 12, 15), history.get(1).day());
        assertEquals(true, history.get(1).upcoming());
    }

    @Test
    void newestReportSetsHeadlineWhileAllTodaysReportsRemainCounted() {
        AdjustableClock clock = new AdjustableClock("2026-12-14T15:00:00Z");
        LineController controller = controller(clock);
        assertEquals(HttpStatus.OK, controller.report(new LineController.Report("none"), UUID.randomUUID().toString()).getStatusCode());
        assertEquals(HttpStatus.OK, controller.report(new LineController.Report("none"), UUID.randomUUID().toString()).getStatusCode());

        clock.set("2026-12-14T16:00:00Z");
        assertEquals(HttpStatus.OK, controller.report(new LineController.Report("over50"), UUID.randomUUID().toString()).getStatusCode());
        assertEquals("over50", controller.status().get("size"));
        assertEquals(3, controller.status().get("total"));
        assertEquals(2, ((java.util.Map<?, ?>) controller.status().get("counts")).get("none"));
    }
}
