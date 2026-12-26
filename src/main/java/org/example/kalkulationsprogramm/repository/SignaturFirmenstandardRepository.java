package org.example.kalkulationsprogramm.repository;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.SignaturFirmenstandard;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface SignaturFirmenstandardRepository extends JpaRepository<SignaturFirmenstandard, Long> {

    default Optional<SignaturFirmenstandard> finde() {
        return findById(SignaturFirmenstandard.EINZIGE_ID);
    }

    /**
     * Wie {@link #finde()}, sperrt die Zeile aber bis zum Ende der Transaktion: Zwei Abgleiche zur gleichen Zeit
     * laufen so nacheinander und legen keinem Benutzer zwei Signaturen an.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SignaturFirmenstandard s WHERE s.id = :id")
    Optional<SignaturFirmenstandard> findeGesperrt(@Param("id") Long id);
}
