package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.OooReplyLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OooReplyLogRepository extends JpaRepository<OooReplyLog, Long> {

    boolean existsByScheduleIdAndSenderAddressIgnoreCase(Long scheduleId, String senderAddress);

    /** Vergisst, wem diese Notiz schon geantwortet hat. */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM OooReplyLog l WHERE l.scheduleId = :scheduleId")
    int loescheFuerNotiz(@Param("scheduleId") Long scheduleId);
}
