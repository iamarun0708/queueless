package app.queueless;

import java.time.*;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

record QueueInfo(String code, String name, ServiceQueue.Status status) {}
record TicketView(UUID ticketKey, QueueInfo queue, int tokenNumber, LocalDate tokenDate,
                  Ticket.Status status, long peopleAhead, Integer nowServing) {}

class QueueError extends RuntimeException {
    final HttpStatus status;
    QueueError(HttpStatus status, String message) { super(message); this.status = status; }
}

@Service
@Transactional(readOnly=true)
class QueueService {
    private final Queues queues;
    private final Tickets tickets;
    private final Clock clock;

    QueueService(Queues queues, Tickets tickets, Clock clock) {
        this.queues = queues;
        this.tickets = tickets;
        this.clock = clock;
    }

    private QueueError missing() { return new QueueError(HttpStatus.NOT_FOUND, "Queue or ticket could not be found."); }
    private QueueInfo info(ServiceQueue q) { return new QueueInfo(q.code, q.name, q.status); }
    QueueInfo queue(String code) { return info(queues.findByCode(code).orElseThrow(this::missing)); }

    @Transactional
    public TicketView join(String code, String name, String phone) {
        var q = queues.lockByCode(code).orElseThrow(this::missing);
        if (q.status == ServiceQueue.Status.PAUSED) throw new QueueError(HttpStatus.CONFLICT, "This queue is paused.");
        var now = clock.instant();
        var today = LocalDate.ofInstant(now, clock.getZone());
        if (!today.equals(q.tokenDate)) {
            q.tokenDate = today;
            q.lastTokenNumber = 0;
        }
        var t = new Ticket();
        t.queue = q;
        t.tokenDate = today;
        t.tokenNumber = ++q.lastTokenNumber;
        t.customerName = name.strip();
        t.phone = phone == null || phone.isBlank() ? null : phone.strip();
        t.createdAt = now;
        return view(tickets.save(t));
    }

    public TicketView ticket(UUID key) { return view(tickets.findByTicketKey(key).orElseThrow(this::missing)); }

    @Transactional
    public TicketView cancel(UUID key) {
        var code = tickets.queueCode(key).orElseThrow(this::missing);
        queues.lockByCode(code).orElseThrow(this::missing);
        var t = tickets.findByTicketKey(key).orElseThrow(this::missing);
        if (t.status != Ticket.Status.WAITING) throw new QueueError(HttpStatus.CONFLICT, "Only waiting tickets can be cancelled.");
        t.status = Ticket.Status.CANCELLED;
        t.finishedAt = clock.instant();
        return view(t);
    }

    private TicketView view(Ticket t) {
        long ahead = t.status == Ticket.Status.WAITING
            ? tickets.countByQueueAndTokenDateAndStatusAndTokenNumberLessThan(t.queue, t.tokenDate, Ticket.Status.WAITING, t.tokenNumber) : 0;
        var serving = tickets.findFirstByQueueAndStatusOrderByCalledAtDesc(t.queue, Ticket.Status.SERVING);
        return new TicketView(t.ticketKey, info(t.queue), t.tokenNumber, t.tokenDate, t.status, ahead,
                serving.map(s -> s.tokenNumber).orElse(null));
    }
}
