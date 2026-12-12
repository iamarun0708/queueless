package app.queueless;

import java.time.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class QueueLess {
    public static void main(String[] args) {
        String secret = System.getenv("QUEUELESS_DB_PASSWORD");
        if (secret == null || !secret.matches("[A-Za-z0-9]{32,128}")) {
            throw new IllegalStateException("Set QUEUELESS_DB_PASSWORD to 32–128 random alphanumeric characters.");
        }
        SpringApplication.run(QueueLess.class, args);
    }

    @Bean Clock clock(@Value("${app.zone}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
