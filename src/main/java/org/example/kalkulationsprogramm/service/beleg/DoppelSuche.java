package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Findet das Lieferanten-Dokument, das ein Scan nur wiederholt. Was ein Doppel ist, sagt {@link DokumentMerkmale}. */
@Component
@RequiredArgsConstructor
public class DoppelSuche {

    private final LieferantGeschaeftsdokumentRepository geschaeftsdaten;
    private final BelegRepository belege;

    /**
     * @param eigenesDokument Dokument des Belegs selbst, zählt nicht als Doppel; darf {@code null} sein
     * @return bei mehreren das schon zugeordnete, sonst das älteste
     */
    Optional<LieferantDokument> finde(DokumentMerkmale gesucht, Long eigenesDokument) {
        if (gesucht.lieferantId() == null || gesucht.nummer() == null) {
            return Optional.empty();
        }
        return waehle(geschaeftsdaten.findByLieferantIdAndDokumentNummer(gesucht.lieferantId(), gesucht.nummer()),
                gesucht, eigenesDokument);
    }

    /**
     * Wie {@link #istDoppel} für eine ganze Seite, mit einer Abfrage.
     *
     * @param ohneDokument Belege, die selbst kein Lieferanten-Dokument haben
     * @return je Beleg-ID das vorhandene Dokument; Belege ohne Doppel fehlen
     */
    public Map<Long, Long> findeZuBelegen(List<Beleg> ohneDokument) {
        Map<Long, DokumentMerkmale> gesucht = new LinkedHashMap<>();
        for (Beleg beleg : ohneDokument) {
            KettenStand stand = KettenStand.von(beleg);
            if (stand.gehoertInKette() && stand.nummer() != null) {
                gesucht.put(beleg.getId(), DokumentMerkmale.von(stand));
            }
        }
        if (gesucht.isEmpty()) {
            return Map.of();
        }
        Map<String, List<LieferantGeschaeftsdokument>> treffer = geschaeftsdaten.findeZuNummern(
                        gesucht.values().stream().map(DokumentMerkmale::lieferantId).collect(Collectors.toSet()),
                        gesucht.values().stream().map(m -> klein(m.nummer())).collect(Collectors.toSet())).stream()
                .collect(Collectors.groupingBy(d -> klein(d.getDokumentNummer())));
        Map<Long, Long> ergebnis = new HashMap<>();
        gesucht.forEach((belegId, merkmale) -> waehle(treffer.getOrDefault(klein(merkmale.nummer()), List.of()).stream()
                .filter(d -> merkmale.lieferantId().equals(d.getDokument().getLieferant().getId())).toList(),
                merkmale, null).ifPresent(d -> ergebnis.put(belegId, d.getId())));
        return ergebnis;
    }

    private static String klein(String nummer) {
        return nummer.toLowerCase(Locale.ROOT);
    }

    private static Optional<LieferantDokument> waehle(List<LieferantGeschaeftsdokument> gleicheNummer,
                                                      DokumentMerkmale gesucht, Long eigenesDokument) {
        return gleicheNummer.stream()
                .map(LieferantGeschaeftsdokument::getDokument)
                .filter(d -> !d.getId().equals(eigenesDokument))
                .filter(d -> gesucht.gleichesPapier(DokumentMerkmale.von(d)))
                .min(Comparator.comparing((LieferantDokument d) -> !istZugeordnet(d))
                        .thenComparing(LieferantDokument::getId));
    }

    /** Wiederholt der Beleg nur ein Dokument, das es beim Lieferanten schon gibt? Er selbst hat noch keins. */
    boolean istDoppel(Beleg belegOhneDokument) {
        return finde(belegOhneDokument).isPresent();
    }

    /** Das Dokument, das der Beleg nur wiederholt; er selbst hat noch keins. */
    Optional<LieferantDokument> finde(Beleg belegOhneDokument) {
        KettenStand stand = KettenStand.von(belegOhneDokument);
        return stand.gehoertInKette() ? finde(DokumentMerkmale.von(stand), null) : Optional.empty();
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
        if (istAndereArt(typ, dokument.getTyp())) {
            return true;
        }
        return dokument.getBeleg() != null && brutto != null && vorhanden.getBetragBrutto() != null
                && !DokumentMerkmale.gleicherBetrag(brutto, vorhanden.getBetragBrutto())
                && !DokumentMerkmale.gleicherBetrag(brutto, dokument.getBeleg().getBetragBrutto());
    }

    private static boolean istAndereArt(LieferantDokumentTyp typ, LieferantDokumentTyp vorhanden) {
        return typ != null && KettenStand.art(typ) != KettenStand.art(vorhanden);
    }

    /**
     * Wie {@link #nummerVergeben} für Kassenbons: Sie haben kein Lieferanten-Dokument, ihre Kosten stehen am Beleg.
     * Kommt dieselbe Rechnung danach per E-Mail oder Upload, darf sie nicht noch einmal entstehen, sonst zählten die
     * Kosten doppelt und sie stünde als offen da. Ungeprüfte Bons zählen nicht: Dort meldet das Prüfen das Doppel.
     *
     * @param typ Art des neuen Dokuments, {@code null} = unbekannt
     */
    public boolean istAlsKassenbonGebucht(Long lieferantId, String nummer, LieferantDokumentTyp typ,
                                          BigDecimal brutto) {
        String gesucht = KettenStand.nummer(nummer);
        if (gesucht == null || istAndereArt(typ, LieferantDokumentTyp.BELEG)) {
            return false;
        }
        return belege.findeGepruefteKassenbons(lieferantId, klein(gesucht)).stream().map(KettenStand::von)
                .filter(KettenStand::gehoertInKette)
                .anyMatch(bon -> brutto == null || bon.brutto() == null
                        || DokumentMerkmale.gleicherBetrag(brutto, bon.brutto())
                        || DokumentMerkmale.gleicherBetrag(brutto, bon.bruttoVoll()));
    }

    /** Kosten sind schon verteilt oder bewusst als Lagerbestellung abgelegt. */
    static boolean istZugeordnet(LieferantDokument dokument) {
        return !dokument.getProjektAnteile().isEmpty() || dokument.getGeschaeftsdaten() != null
                && Boolean.TRUE.equals(dokument.getGeschaeftsdaten().getLagerbestellung());
    }
}
