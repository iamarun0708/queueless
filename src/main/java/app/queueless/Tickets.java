package app.queueless;

import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

interface Tickets extends JpaRepository<Ticket, Long> {
    @EntityGraph(attributePaths="queue")
    Optional<Ticket> findByTicketKey(UUID key);
    @Query("select t.queue.code from Ticket t where t.ticketKey = :key")
    Optional<String> queueCode(@Param("key") UUID key);
    long countByQueueAndTokenDateAndStatusAndTokenNumberLessThan(ServiceQueue queue, LocalDate day, Ticket.Status status, int number);
    Optional<Ticket> findFirstByQueueAndStatusOrderByCalledAtDesc(ServiceQueue queue, Ticket.Status status);
}
