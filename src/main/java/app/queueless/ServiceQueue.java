package app.queueless;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
class ServiceQueue {
    enum Status { OPEN, PAUSED }
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @Column(nullable=false, unique=true) String code;
    @Column(nullable=false) String name;
    @Enumerated(EnumType.STRING) @Column(nullable=false) Status status = Status.OPEN;
    int defaultServiceMinutes = 5;
    int lastTokenNumber;
    LocalDate tokenDate;
}
