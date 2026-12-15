package com.bhavashesh.radar;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.net.URI;

@SpringBootApplication
public class OpportunityRadarApplication {

    public static void main(String[] args) {
        configureCloudDatabase();
        SpringApplication.run(OpportunityRadarApplication.class, args);
    }

    static void configureCloudDatabase() {
        String explicitJdbc = System.getenv("SPRING_DATASOURCE_URL");
        if (explicitJdbc != null && !explicitJdbc.isBlank()) {
            return;
        }

        // Support Render fromDatabase host/port/database env vars
        String dbHost = System.getenv("RENDER_DB_HOST");
        String dbName = System.getenv("RENDER_DB_NAME");
        if (dbHost != null && !dbHost.isBlank() && dbName != null && !dbName.isBlank()) {
            String dbPort = System.getenv("RENDER_DB_PORT");
            String port = (dbPort != null && !dbPort.isBlank()) ? dbPort.trim() : "5432";
            System.setProperty("spring.datasource.url",
                    "jdbc:postgresql://" + dbHost.trim() + ":" + port + "/" + dbName.trim());
            return;
        }

        // Support Railway / Heroku / Render DATABASE_URL (postgres://user:pass@host:port/db)
        String databaseUrl = System.getenv("DATABASE_URL");
        if (databaseUrl != null && (databaseUrl.startsWith("postgres://") || databaseUrl.startsWith("postgresql://"))) {
            try {
                URI uri = URI.create(databaseUrl.trim());
                int port = uri.getPort() > 0 ? uri.getPort() : 5432;
                String jdbcUrl = "jdbc:postgresql://" + uri.getHost() + ":" + port + uri.getPath();
                System.setProperty("spring.datasource.url", jdbcUrl);
                if (uri.getUserInfo() != null && uri.getUserInfo().contains(":")) {
                    String[] creds = uri.getUserInfo().split(":", 2);
                    System.setProperty("spring.datasource.username", creds[0]);
                    System.setProperty("spring.datasource.password", creds[1]);
                }
            } catch (Exception ignored) {
            }
        }
    }
}
