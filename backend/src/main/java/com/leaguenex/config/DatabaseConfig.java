package com.leaguenex.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DatabaseConfig {

    @Bean
    public DataSource dataSource(
            @Value("${DATABASE_URL:}") String databaseUrl,
            @Value("${DB_HOST:localhost}") String dbHost,
            @Value("${DB_PORT:5432}") String dbPort,
            @Value("${DB_NAME:leaguenex_db}") String dbName,
            @Value("${DB_USERNAME:}") String dbUsername,
            @Value("${DB_PASSWORD:}") String dbPassword,
            @Value("${leaguenex.db.pool.max-size:20}") int maxPoolSize,
            @Value("${leaguenex.db.pool.min-idle:5}") int minIdle,
            @Value("${leaguenex.db.pool.connection-timeout-ms:30000}") long connectionTimeoutMs,
            @Value("${leaguenex.db.pool.idle-timeout-ms:600000}") long idleTimeoutMs,
            @Value("${leaguenex.db.pool.max-lifetime-ms:1800000}") long maxLifetimeMs
    ) {
        HikariConfig config = new HikariConfig();
        config.setPoolName("LeaguenexHikariPool");
        config.setMaximumPoolSize(maxPoolSize);
        config.setMinimumIdle(minIdle);
        config.setConnectionTimeout(connectionTimeoutMs);
        config.setIdleTimeout(idleTimeoutMs);
        config.setMaxLifetime(maxLifetimeMs);

        if (databaseUrl == null || databaseUrl.isBlank()) {
            config.setJdbcUrl("jdbc:postgresql://" + dbHost + ":" + dbPort + "/" + dbName);
            config.setUsername(dbUsername);
            config.setPassword(dbPassword);
        } else if (databaseUrl.startsWith("jdbc:")) {
            config.setJdbcUrl(databaseUrl);
            config.setUsername(dbUsername);
            config.setPassword(dbPassword);
        } else {
            URI uri = URI.create(databaseUrl);
            String host = uri.getHost() != null ? uri.getHost() : dbHost;
            int port = uri.getPort() > 0 ? uri.getPort() : Integer.parseInt(dbPort);
            String path = (uri.getPath() != null && !uri.getPath().isBlank()) ? uri.getPath() : "/" + dbName;
            String query = uri.getRawQuery();
            config.setJdbcUrl("jdbc:postgresql://" + host + ":" + port + path + (query != null ? "?" + query : ""));

            String userInfo = uri.getRawUserInfo();
            if (userInfo != null && userInfo.contains(":")) {
                String[] parts = userInfo.split(":", 2);
                config.setUsername(URLDecoder.decode(parts[0], StandardCharsets.UTF_8));
                config.setPassword(URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
            } else {
                config.setUsername(dbUsername);
                config.setPassword(dbPassword);
            }
        }

        return new HikariDataSource(config);
    }
}
