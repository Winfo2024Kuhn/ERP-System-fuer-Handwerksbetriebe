package org.example.kalkulationsprogramm.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.SignaturPersonAngaben;
import org.example.kalkulationsprogramm.dto.signatur.SignaturPerson;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SignaturPersonAngabenRepository extends JpaRepository<SignaturPersonAngaben, Long> {

    Optional<SignaturPersonAngaben> findByProfilId(Long profilId);

    List<SignaturPersonAngaben> findByProfilIdIn(Collection<Long> profilIds);

    /** Angaben für Listen: Statt des Fotos (bis 1 MB) steht nur {@code "ja"}, leer oder {@code null} da. */
    record OhneFoto(Long profilId, SignaturPerson person) {
        public OhneFoto(Long profilId, String name, String position, String abteilung, String telefon, String mobil, String email,
                Integer foto) {
            this(profilId, new SignaturPerson(name, position, abteilung, telefon, mobil, email,
                    foto == 0 ? null : foto == 1 ? "" : "ja"));
        }
    }

    @Query("SELECT new org.example.kalkulationsprogramm.repository.SignaturPersonAngabenRepository$OhneFoto(a.profil.id, a.name, "
            + "a.position, a.abteilung, a.telefon, a.mobil, a.email, "
            + "CASE WHEN a.fotoUrl IS NULL THEN 0 WHEN a.fotoUrl = '' THEN 1 ELSE 2 END) "
            + "FROM SignaturPersonAngaben a WHERE a.profil.id IN (:profilIds)")
    List<OhneFoto> findOhneFoto(@Param("profilIds") Collection<Long> profilIds);
}
