package app.queueless;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class PostgresTest {
    private final String password = UUID.randomUUID().toString();
    private final PostgreSQLContainer db = new PostgreSQLContainer("pgvector/pgvector:pg16")
            .withDatabaseName("queueless")
            .withUsername("postgres")
            .withEnv("QUEUELESS_DB_PASSWORD", password)
            .withCopyFileToContainer(MountableFile.forHostPath("db/init/01-queueless.sh", 0755),
                    "/docker-entrypoint-initdb.d/01-queueless.sh");

    @BeforeAll void startDatabase() { db.start(); }
    @AfterAll void stopDatabase() { db.stop(); }

    Map<String,Object> databaseProperties() {
        return Map.of("spring.datasource.url", db.getJdbcUrl(),
                "spring.datasource.username", "queueless", "spring.datasource.password", password,
                "spring.jpa.hibernate.ddl-auto", "validate", "app.zone", "Asia/Kolkata");
    }

    ConfigurableApplicationContext startApplication() {
        String[] args = databaseProperties().entrySet().stream()
                .map(e -> "--" + e.getKey() + "=" + e.getValue()).toArray(String[]::new);
        return new SpringApplicationBuilder(QueueLess.class).web(WebApplicationType.NONE).run(args);
    }
}
