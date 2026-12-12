package app.queueless;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

interface Queues extends JpaRepository<ServiceQueue, Long> {
    Optional<ServiceQueue> findByCode(String code);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from ServiceQueue q where q.code = :code")
    Optional<ServiceQueue> lockByCode(@Param("code") String code);
}
