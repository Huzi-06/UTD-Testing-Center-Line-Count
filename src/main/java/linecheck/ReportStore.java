package linecheck;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class ReportStore {
    record Entry(String size, long at) {}
    record DayCount(LocalDate day, String size, int count) {}

    private final JdbcTemplate jdbc;

    ReportStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS line_reports (
                    report_day DATE NOT NULL,
                    browser_id VARCHAR(36) NOT NULL,
                    size VARCHAR(16) NOT NULL,
                    reported_at BIGINT NOT NULL,
                    PRIMARY KEY (report_day, browser_id)
                )
                """);
    }

    void deleteBefore(LocalDate day) {
        jdbc.update("DELETE FROM line_reports WHERE report_day < ?", Date.valueOf(day));
    }

    List<Entry> forDay(LocalDate day, long now) {
        return jdbc.query("""
                SELECT size, reported_at FROM line_reports
                WHERE report_day = ? AND reported_at <= ?
                ORDER BY reported_at DESC, browser_id ASC
                """, (rs, row) -> new Entry(rs.getString(1), rs.getLong(2)),
                Date.valueOf(day), now);
    }

    List<DayCount> countsByDay(LocalDate firstDay, LocalDate lastDay) {
        return jdbc.query("""
                SELECT report_day, size, COUNT(*) FROM line_reports
                WHERE report_day BETWEEN ? AND ?
                GROUP BY report_day, size
                ORDER BY report_day DESC, size ASC
                """, (rs, row) -> new DayCount(
                        rs.getDate(1).toLocalDate(), rs.getString(2), rs.getInt(3)),
                Date.valueOf(firstDay), Date.valueOf(lastDay));
    }

    Long lastReportAt(LocalDate day, String browserId) {
        List<Long> rows = jdbc.query("""
                SELECT reported_at FROM line_reports WHERE report_day = ? AND browser_id = ?
                """, (rs, row) -> rs.getLong(1), Date.valueOf(day), browserId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    void save(LocalDate day, String browserId, String size, long at) {
        Date reportDay = Date.valueOf(day);
        int updated = jdbc.update("""
                UPDATE line_reports SET size = ?, reported_at = ?
                WHERE report_day = ? AND browser_id = ?
                """, size, at, reportDay, browserId);
        if (updated != 0) return;
        try {
            jdbc.update("""
                    INSERT INTO line_reports (report_day, browser_id, size, reported_at)
                    VALUES (?, ?, ?, ?)
                    """, reportDay, browserId, size, at);
        } catch (DuplicateKeyException concurrentInsert) {
            jdbc.update("""
                    UPDATE line_reports SET size = ?, reported_at = ?
                    WHERE report_day = ? AND browser_id = ?
                    """, size, at, reportDay, browserId);
        }
    }
}
