package linecheck;

import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class NeonDataSourceConfig {
    @Bean
    @ConditionalOnProperty(name = "DATABASE_URL")
    @ConditionalOnProperty(name = "spring.datasource.url", matchIfMissing = true)
    HikariDataSource neonDataSource() {
        URI uri = URI.create(System.getenv("DATABASE_URL"));
        if (!"postgresql".equals(uri.getScheme()) && !"postgres".equals(uri.getScheme())) {
            throw new IllegalArgumentException("DATABASE_URL must be a PostgreSQL URL");
        }
        String userInfo = uri.getUserInfo();
        if (userInfo == null || !userInfo.contains(":")) {
            throw new IllegalArgumentException("DATABASE_URL must include a username and password");
        }
        String[] credentials = userInfo.split(":", 2);
        String jdbcUrl = "jdbc:postgresql://" + uri.getHost()
                + (uri.getPort() == -1 ? "" : ":" + uri.getPort())
                + uri.getRawPath()
                + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(jdbcUrl);
        dataSource.setUsername(credentials[0]);
        dataSource.setPassword(credentials[1]);
        dataSource.setMaximumPoolSize(3);
        return dataSource;
    }
}
