package app.queueless;

import jakarta.persistence.*;

@Entity
class StaffUser {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @Column(nullable=false, unique=true) String username;
    @Column(nullable=false, length=60) String passwordHash;
}
