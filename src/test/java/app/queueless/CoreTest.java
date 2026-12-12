package app.queueless;

import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;
import jakarta.validation.Validation;
import org.junit.jupiter.api.*;
import org.springframework.context.ConfigurableApplicationContext;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CoreTest extends PostgresTest {
    ConfigurableApplicationContext context;
    QueueService service;
    Queues queues;
    Tickets tickets;
    String code;

    @BeforeAll void boot() {
        context = startApplication();
        service = context.getBean(QueueService.class);
        queues = context.getBean(Queues.class);
        tickets = context.getBean(Tickets.class);
    }
    @BeforeEach void queue() {
        var q = new ServiceQueue();
        q.code = UUID.randomUUID().toString();
        q.name = "Office";
        queues.save(q);
        code = q.code;
    }
    @AfterAll void close() { if (context != null) context.close(); }

    @Test void twentySimultaneousJoins() throws Exception {
        var pool = Executors.newFixedThreadPool(20);
        var ready = new CyclicBarrier(20);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < 20; i++) results.add(pool.submit(() -> {
                ready.await(10, TimeUnit.SECONDS);
                return service.join(code, "Visitor", null).tokenNumber();
            }));
            var numbers = new TreeSet<Integer>();
            for (var f : results) numbers.add(f.get(30, TimeUnit.SECONDS));
            assertEquals(IntStream.rangeClosed(1,20).boxed().toList(), List.copyOf(numbers));
        } finally { pool.shutdownNow(); }
    }

    @Test void cancellationUpdatesPositionWithoutReusingNumber() {
        var first = service.join(code, "One", null);
        var next = service.join(code, "Two", null);
        assertEquals(1, next.peopleAhead());
        assertEquals(code, service.ticket(next.ticketKey()).queue().code());
        assertEquals(Ticket.Status.CANCELLED, service.cancel(first.ticketKey()).status());
        assertEquals(0, service.ticket(next.ticketKey()).peopleAhead());
        assertEquals(409, assertThrows(QueueError.class, () -> service.cancel(first.ticketKey())).status.value());
        assertEquals(3, service.join(code, "Three", null).tokenNumber());
    }

    @Test void newDayAndIndependentQueueStartAtOne() {
        var q = queues.findByCode(code).orElseThrow();
        q.lastTokenNumber = 53;
        q.tokenDate = LocalDate.now(context.getBean(Clock.class)).minusDays(1);
        queues.save(q);
        assertEquals(1, service.join(code, "First", null).tokenNumber());
        assertEquals(1, service.join("reception", "Second queue", null).tokenNumber());
    }

    @Test void pausedQueueAndUnknownKey() {
        var q = queues.findByCode(code).orElseThrow();
        q.status = ServiceQueue.Status.PAUSED;
        queues.save(q);
        assertEquals(409, assertThrows(QueueError.class, () -> service.join(code, "Name", null)).status.value());
        assertEquals(404, assertThrows(QueueError.class, () -> service.ticket(UUID.randomUUID())).status.value());
    }

    @Test void servingTicketCannotBeCancelled() {
        var key = service.join(code, "Visitor", null).ticketKey();
        var ticket = tickets.findByTicketKey(key).orElseThrow();
        ticket.status = Ticket.Status.SERVING;
        tickets.save(ticket);
        assertEquals(409, assertThrows(QueueError.class, () -> service.cancel(key)).status.value());
        assertEquals(1, service.ticket(key).nowServing());
    }

    @Test void validatesNameAndOptionalPhone() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(new QueueApi.Join("Asha", null)).isEmpty());
            assertTrue(validator.validate(new QueueApi.Join("Asha", "+91 98765 43210")).isEmpty());
            assertFalse(validator.validate(new QueueApi.Join(" ", "phone")).isEmpty());
            assertFalse(validator.validate(new QueueApi.Join("X".repeat(81), "")).isEmpty());
        }
    }
}
