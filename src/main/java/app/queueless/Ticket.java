package app.queueless;

import jakarta.persistence.*;
import java.time.*;
import java.util.UUID;

@Entity
@Table(uniqueConstraints=@UniqueConstraint(columnNames={"queue_id","token_date","token_number"}))
class Ticket {
    enum Status { WAITING, SERVING, DONE, NO_SHOW, CANCELLED }
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @Column(nullable=false, unique=true) UUID ticketKey = UUID.randomUUID();
    @ManyToOne(optional=false, fetch=FetchType.LAZY) @JoinColumn(name="queue_id") ServiceQueue queue;
    @Column(name="token_date", nullable=false) LocalDate tokenDate;
    @Column(name="token_number", nullable=false) int tokenNumber;
    @Column(nullable=false, length=80) String customerName;
    @Column(length=24) String phone;
    @Enumerated(EnumType.STRING) @Column(nullable=false) Status status = Status.WAITING;
    @Column(nullable=false) Instant createdAt;
    Instant calledAt;
    Instant finishedAt;
}
