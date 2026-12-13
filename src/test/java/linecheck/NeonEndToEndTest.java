package linecheck;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Date;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

@EnabledIfEnvironmentVariable(named = "RUN_NEON_E2E", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(NeonEndToEndTest.FixedClock.class)
class NeonEndToEndTest {
    private static final LocalDate DAY = LocalDate.of(2026, 12, 12);

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(Instant.parse("2026-12-12T22:59:00Z"), ZoneOffset.UTC);
        }
    }

    @Value("${local.server.port}") int port;
    @Autowired JdbcTemplate jdbc;

    @Test
    void reportSurvivesHttpRoundTripInNeon() throws Exception {
        String browserId = UUID.randomUUID().toString();
        HttpClient client = HttpClient.newHttpClient();
        try {
            HttpRequest post = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/report"))
                    .header("Content-Type", "application/json")
                    .header("Cookie", "who=" + browserId)
                    .POST(HttpRequest.BodyPublishers.ofString("{\"size\":\"under20\"}"))
                    .build();
            assertEquals(200, client.send(post, HttpResponse.BodyHandlers.ofString()).statusCode());

            Integer stored = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM line_reports
                    WHERE report_day = ? AND browser_id = ? AND size = ?
                    """, Integer.class, Date.valueOf(DAY), browserId, "under20");
            assertEquals(1, stored);

            HttpRequest get = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/status"))
                    .GET().build();
            HttpResponse<String> status = client.send(get, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, status.statusCode());
            assertTrue(status.body().contains("\"size\":\"under20\""), status.body());
            assertTrue(status.body().contains("\"open\":true"), status.body());
        } finally {
            jdbc.update("DELETE FROM line_reports WHERE report_day = ? AND browser_id = ?",
                    Date.valueOf(DAY), browserId);
        }
    }
}
