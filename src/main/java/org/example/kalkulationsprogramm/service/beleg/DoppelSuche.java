package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Findet das Lieferanten-Dokument, das ein Scan nur wiederholt. Was ein Doppel ist, sagt {@link DokumentMerkmale}. */
@Component
@RequiredArgsConstructor
public class DoppelSuche {

    private final LieferantGeschaeftsdokumentRepository geschaeftsdaten;

    /**
     * @param eigenesDokument Dokument des Belegs selbst, zählt nicht als Doppel; darf {@code null} sein
     * @return bei mehreren das schon zugeordnete, sonst das älteste
     */
    Optional<LieferantDokument> finde(DokumentMerkmale gesucht, Long eigenesDokument) {
        if (gesucht.lieferantId() == null || gesucht.nummer() == null) {
            return Optional.empty();
        }
        return geschaeftsdaten.findByLieferantIdAndDokumentNummer(gesucht.lieferantId(), gesucht.nummer()).stream()
                .map(LieferantGeschaeftsdokument::getDokument)
                .filter(d -> !d.getId().equals(eigenesDokument))
                .filter(d -> gesucht.gleichesPapier(DokumentMerkmale.von(d)))
                .min(Comparator.comparing((LieferantDokument d) -> !istZugeordnet(d))
                        .thenComparing(LieferantDokument::getId));
    }

    /** Wiederholt der Beleg nur ein Dokument, das es beim Lieferanten schon gibt? Er selbst hat noch keins. */
    boolean istDoppel(Beleg belegOhneDokument) {
        KettenStand stand = KettenStand.von(belegOhneDokument);
        return stand.gehoertInKette() && finde(DokumentMerkmale.von(stand), null).isPresent();
    }

    /**
     * Für Dokumente, die nicht aus dem Scanner kommen (E-Mail, Import): Ist die Nummer beim Lieferanten schon
     * vergeben? Nein, wenn jedes Dokument mit dieser Nummer sicher ein anderes Papier ist: eine andere Art
     * (Auftragsbestätigung und Rechnung „123“) oder ein Scan über einen anderen Betrag (Kassen vergeben Nummern neu).
     * Im Zweifel ja, damit nichts doppelt bezahlt wird. Zwei Dokumente ohne Scan mit gleicher Nummer und Art gelten
     * auch bei anderem Betrag als dasselbe, denn eine XML kommt oft nach dem falsch gelesenen PDF.
     *
     * @param treffer Dokumente des Lieferanten mit dieser Nummer
     * @param typ     Art des neuen Dokuments, {@code null} = unbekannt
     */
    public static boolean nummerVergeben(List<LieferantGeschaeftsdokument> treffer, LieferantDokumentTyp typ,
                                         BigDecimal brutto) {
        return treffer.isEmpty() || treffer.stream().anyMatch(daten -> !istAnderesPapier(daten, typ, brutto));
    }

    private static boolean istAnderesPapier(LieferantGeschaeftsdokument vorhanden, LieferantDokumentTyp typ,
                                            BigDecimal brutto) {
        LieferantDokument dokument = vorhanden.getDokument();
        if (dokument == null) {
            return false;
        }
        if (typ != null && KettenStand.art(typ) != KettenStand.art(dokument.getTyp())) {
            return true;
        }
        return dokument.getBeleg() != null && brutto != null && vorhanden.getBetragBrutto() != null
                && !DokumentMerkmale.gleicherBetrag(brutto, vorhanden.getBetragBrutto())
                && !DokumentMerkmale.gleicherBetrag(brutto, dokument.getBeleg().getBetragBrutto());
    }

    /** Kosten sind schon verteilt oder bewusst als Lagerbestellung abgelegt. */
    static boolean istZugeordnet(LieferantDokument dokument) {
        return !dokument.getProjektAnteile().isEmpty() || dokument.getGeschaeftsdaten() != null
                && Boolean.TRUE.equals(dokument.getGeschaeftsdaten().getLagerbestellung());
    }
}
