package app.queueless;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

class StorageTest extends PostgresTest {
    @Test void migratedDatabasePreservesTicketAndCounterAcrossRestart() {
        UUID key;
        try (var first = startApplication()) {
            key = first.getBean(QueueService.class).join("reception", "Visitor", null).ticketKey();
        }
        try (var second = startApplication()) {
            var service = second.getBean(QueueService.class);
            assertEquals("Reception", service.ticket(key).queue().name());
            assertEquals(2, service.join("reception", "Another visitor", null).tokenNumber());
        }
    }

    @Test void schemaEnforcesDailyNumbersAndOneServingTicket() {
        try (var context = startApplication()) {
            var db = context.getBean(JdbcTemplate.class);
            assertEquals(1, db.queryForObject("SELECT count(*) FROM pg_extension WHERE extname='vector'", Integer.class));
            db.update("INSERT INTO service_queue(code,name,status,default_service_minutes) VALUES ('checks','Checks','OPEN',5)");
            var service = context.getBean(QueueService.class);
            var first = service.join("checks", "One", null);
            var second = service.join("checks", "Two", null);
            db.update("UPDATE ticket SET status='SERVING' WHERE ticket_key=?", first.ticketKey());
            assertThrows(DataIntegrityViolationException.class, () ->
                    db.update("UPDATE ticket SET status='SERVING' WHERE ticket_key=?", second.ticketKey()));
            assertThrows(DataIntegrityViolationException.class, () ->
                    db.update("UPDATE ticket SET token_number=? WHERE ticket_key=?", first.tokenNumber(), second.ticketKey()));
            assertThrows(DataIntegrityViolationException.class, () ->
                    db.update("UPDATE ticket SET status='INVALID' WHERE ticket_key=?", second.ticketKey()));
        }
    }
}
