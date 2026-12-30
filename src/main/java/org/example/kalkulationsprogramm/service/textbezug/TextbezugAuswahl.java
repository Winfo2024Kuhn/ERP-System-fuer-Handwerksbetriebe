package org.example.kalkulationsprogramm.service.textbezug;

import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantDokumentVerknuepfungSperre;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;
import org.example.kalkulationsprogramm.service.fassung.Fassungen;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Entscheidet, zu welchen Auftragsbestätigungen und Lieferscheinen eine E-Rechnung laut ihrem PDF-Text
 * gehört. Jeder Beleg, dessen eigene Nummer der Text nennt, zählt – eine Rechnung über drei Lieferscheine
 * bekommt alle drei. Datumsfenster und Streuung (Kundennummer) sind die Regeln des
 * {@link LieferantDokumentAbgleich}. Trägt mehr als ein Beleg derselben Art die Nummer, ist sie nicht
 * eindeutig und zählt nicht. Ausnahme: Es sind miteinander verknüpfte Fassungen einer Auftragsbestätigung, dann zählt
 * die neueste.
 */
@Component
@RequiredArgsConstructor
public class TextbezugAuswahl {

    private final LieferantDokumentAbgleich abgleich;

    /** Nummer ohne Schreibweise und Belegart. */
    private record Schluessel(LieferantDokumentTyp typ, String nummer) {
    }

    /** Rechnung mit Daten aus ZUGFeRD/XML und einem PDF des Lieferanten (keine Lesefassung). */
    static boolean istERechnungMitPdf(LieferantDokument dokument) {
        return dokument.getTyp() == LieferantDokumentTyp.RECHNUNG && !dokument.isLesefassung()
                && dokument.getLieferant() != null && dokument.getGeschaeftsdaten() != null
                && dokument.getGeschaeftsdaten().stammtAusERechnung();
    }

    static boolean istBestellbeleg(LieferantDokument dokument) {
        return dokument.getTyp() == LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG
                || dokument.getTyp() == LieferantDokumentTyp.LIEFERSCHEIN;
    }

    /**
     * @param text                    sichtbarer Text der Rechnung
     * @param dokumenteDesLieferanten alle Dokumente desselben Lieferanten (für Eindeutigkeit und Streuung)
     * @param sperren                 von Hand gelöste Paare
     * @return genannte Vorgänger, mit denen die Rechnung noch nicht verknüpft ist
     */
    List<LieferantDokument> neueVorgaenger(LieferantDokument rechnung, String text,
            Collection<LieferantDokument> dokumenteDesLieferanten,
            Collection<LieferantDokumentVerknuepfungSperre> sperren) {
        if (!istERechnungMitPdf(rechnung)) {
            return List.of();
        }
        BelegnummerImText suche = new BelegnummerImText(text, rechnung.getGeschaeftsdaten().getDokumentNummer());
        List<LieferantDokument> genannt = dokumenteDesLieferanten.stream()
                .filter(TextbezugAuswahl::istBestellbeleg)
                .filter(d -> d.getGeschaeftsdaten() != null)
                .filter(d -> suche.nennt(d.getGeschaeftsdaten().getDokumentNummer()))
                .toList();
        if (genannt.isEmpty()) {
            return List.of();
        }
        Map<Schluessel, List<LieferantDokument>> jeNummer = genannt.stream()
                .collect(Collectors.groupingBy(TextbezugAuswahl::schluessel, LinkedHashMap::new, Collectors.toList()));
        LieferantDokumentAbgleich.Merkmalspeicher speicher = abgleich.neuerSpeicher();
        sperren.forEach(s -> speicher.sperre(s.getDokumentId(), s.getVerknuepftId()));
        LieferantDokumentAbgleich.Streuung streuung = abgleich.streuung(dokumenteDesLieferanten, speicher);
        return jeNummer.values().stream()
                .flatMap(gleiche -> eindeutiger(gleiche).stream())
                .filter(d -> !rechnung.getVerknuepfteDokumente().contains(d))
                .filter(d -> !speicher.istGesperrt(rechnung.getId(), d.getId()))
                .filter(d -> passtZeitlich(rechnung.getGeschaeftsdaten(), d.getGeschaeftsdaten(), streuung))
                .toList();
    }

    /** Der einzige Beleg mit dieser Nummer oder die neueste von mehreren verknüpften Fassungen. */
    private static Optional<LieferantDokument> eindeutiger(List<LieferantDokument> gleiche) {
        if (gleiche.size() == 1) {
            return Optional.of(gleiche.getFirst());
        }
        if (!Fassungen.moeglich(gleiche.getFirst().getTyp())) {
            return Optional.empty();
        }
        Long neueste = Fassungen.vonAltNachNeu(gleiche.stream().map(Fassungen.Beleg::von).toList()).getLast().id();
        boolean alleUeberholt = gleiche.stream().filter(d -> !d.getId().equals(neueste))
                .allMatch(alt -> gleiche.stream().anyMatch(neu -> neu.getVerknuepfteDokumente().contains(alt)));
        return alleUeberholt ? gleiche.stream().filter(d -> d.getId().equals(neueste)).findFirst() : Optional.empty();
    }

    private static boolean passtZeitlich(LieferantGeschaeftsdokument rechnung, LieferantGeschaeftsdokument vorgaenger,
            LieferantDokumentAbgleich.Streuung streuung) {
        LocalDate rechnungsDatum = rechnung.getDokumentDatum();
        LocalDate vorgaengerDatum = vorgaenger.getDokumentDatum();
        return LieferantDokumentAbgleich.datumImRechnungsfenster(rechnungsDatum, vorgaengerDatum)
                && LieferantDokumentAbgleich.belegnummerTrennscharf(vorgaenger.getDokumentNummer(), rechnungsDatum,
                        vorgaengerDatum, streuung);
    }

    private static Schluessel schluessel(LieferantDokument d) {
        return new Schluessel(d.getTyp(), BelegnummerImText.normalisiert(d.getGeschaeftsdaten().getDokumentNummer()));
    }
}
