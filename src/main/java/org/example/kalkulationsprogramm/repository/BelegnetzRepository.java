package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Verknüpfungen vieler Lieferanten-Dokumente auf einmal, ohne die Dokumente zu laden. Liest nur. */
public interface BelegnetzRepository extends Repository<LieferantDokument, Long> {

    String KNOTEN = "n.id, n.typ, gd.dokumentNummer, gd.dokumentDatum, n.uploadDatum";
    /** Ein kontrollierter Lieferschein zählt auch ausgeblendet, sonst gäbe Ausblenden die Rechnung still frei. */
    String ZAEHLT = "(n.ausgeblendet = false "
            + "OR EXISTS (SELECT k.id FROM WareneingangKontrolle k WHERE k.lieferschein = n))";

    /** Ein Dokument, so viel wie Zuordnung und Reihenfolge brauchen. */
    record Knoten(Long id, LieferantDokumentTyp typ, String nummer, LocalDate datum, LocalDateTime eingang) {
    }

    /** {@code von} hängt an {@code nach}, egal wer von beiden auf den anderen verweist. */
    record Kante(Long von, Long nachId, LieferantDokumentTyp typ, String nummer, LocalDate datum,
                 LocalDateTime eingang) {

        public Knoten nach() {
            return new Knoten(nachId, typ, nummer, datum, eingang);
        }
    }

    @Query("SELECT new org.example.kalkulationsprogramm.repository.BelegnetzRepository$Knoten(" + KNOTEN + ") "
            + "FROM LieferantDokument n LEFT JOIN n.geschaeftsdaten gd WHERE n.id IN :ids")
    List<Knoten> findeKnoten(@Param("ids") Collection<Long> ids);

    /** Dokumente, auf die eines aus {@code ids} verweist. */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.BelegnetzRepository$Kante(d.id, " + KNOTEN + ") "
            + "FROM LieferantDokument d JOIN d.verknuepfteDokumente n LEFT JOIN n.geschaeftsdaten gd "
            + "WHERE d.id IN :ids AND n.id <> d.id AND " + ZAEHLT)
    List<Kante> findeZiele(@Param("ids") Collection<Long> ids);

    /** Dokumente, die auf eines aus {@code ids} verweisen. */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.BelegnetzRepository$Kante(d.id, " + KNOTEN + ") "
            + "FROM LieferantDokument n JOIN n.verknuepfteDokumente d LEFT JOIN n.geschaeftsdaten gd "
            + "WHERE d.id IN :ids AND n.id <> d.id AND " + ZAEHLT)
    List<Kante> findeVerweisende(@Param("ids") Collection<Long> ids);
}
