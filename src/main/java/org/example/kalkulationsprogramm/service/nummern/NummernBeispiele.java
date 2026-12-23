package org.example.kalkulationsprogramm.service.nummern;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernZaehler;
import org.example.kalkulationsprogramm.dto.Nummern.NummernVorschauDto.Beispiel;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Beispielnummern zu einer Regel, ohne eine Nummer zu verbrauchen: beim gemeinsamen Zählen echte nächste
 * Nummern, beim Zählen je Kunde zwei Aufträge desselben und einer von einem anderen Kunden. Kundennummern
 * im Beispiel sind erfunden (1042, 1043).
 */
@Component
@RequiredArgsConstructor
class NummernBeispiele {

    private static final String KUNDE = "1042";
    private static final String ANDERER_KUNDE = "1043";

    private final MusterNummern musterNummern;
    private final KundenzahlImJahr kundenzahlen;
    private final VergebeneNummern vergebene;

    /**
     * Erste freie Zahl beim gemeinsamen Zählen; {@code null}, wenn je Kunde gezählt wird, das mitgelieferte
     * Verhalten gilt oder weit und breit keine Zahl frei ist.
     */
    Long naechsteNummer(NummernRegelWerte regel, LocalDate tag) {
        if (!zaehltGemeinsam(regel)) {
            return null;
        }
        return freie(regel, tag, lautZaehler(regel, tag)).map(MusterNummern.Treffer::zahl).orElse(null);
    }

    /** Wird fortlaufend für den ganzen Betrieb gezählt, gibt es also „die nächste Nummer“? */
    static boolean zaehltGemeinsam(NummernRegelWerte regel) {
        return regel.eigenesMuster() && !regel.zaehltJeKunde();
    }

    /** Stand des Zählers, auch wenn diese Zahl schon belegt ist. */
    long lautZaehler(NummernRegelWerte regel, LocalDate tag) {
        return musterNummern.naechsteLautZaehler(regel, tag, NummernZaehler.GANZER_BETRIEB);
    }

    /**
     * Ist {@code zahl} genau das, was {@link #naechsteNummer} vorschlägt? Schickt die Seite den Vorschlag
     * zurück, hat niemand etwas geändert. Bei einer selbst gewählten Zahl reicht fast immer ein Blick auf
     * die Zahl davor; gesucht wird nur, wenn sie belegt ist.
     */
    boolean istVorschlag(NummernRegelWerte regel, LocalDate tag, long zahl) {
        long stand = lautZaehler(regel, tag);
        if (zahl <= stand) {
            return zahl == stand;
        }
        boolean davorFrei = freie(regel, tag, zahl - 1).filter(treffer -> treffer.zahl() == zahl - 1).isPresent();
        return !davorFrei && Long.valueOf(zahl).equals(naechsteNummer(regel, tag));
    }

    /** @param naechste gewünschte nächste Zahl beim gemeinsamen Zählen, sonst {@code null}; ohne sie keine Beispiele */
    List<Beispiel> zu(NummernRegelWerte regel, LocalDate tag, Long naechste) {
        if (!regel.eigenesMuster()) {
            return regel.bereich() == NummernBereich.AUFTRAG ? mitgelieferteAuftraege(tag) : List.of();
        }
        if (regel.zaehltJeKunde()) {
            return jeKunde(regel, tag);
        }
        Long erste = naechste == null ? null : freie(regel, tag, naechste).map(MusterNummern.Treffer::zahl).orElse(null);
        if (erste == null) {
            return List.of();
        }
        return regel.bereich() == NummernBereich.DOKUMENT ? dokumente(regel, tag, erste) : fortlaufend(regel, tag, erste);
    }

    private List<Beispiel> mitgelieferteAuftraege(LocalDate tag) {
        return jeKunde(NummernRegelWerte.auslieferung(NummernBereich.AUFTRAG), tag);
    }

    private List<Beispiel> fortlaufend(NummernRegelWerte regel, LocalDate tag, long erste) {
        return List.of(new Beispiel((maennlich(regel) ? "Nächster " : "Nächste ") + sache(regel.bereich()),
                        nummer(regel, regel.praefix(), tag, KUNDE, 0, erste)),
                new Beispiel("Danach", nummer(regel, regel.praefix(), tag, ANDERER_KUNDE, 0, erste + 1)));
    }

    private List<Beispiel> dokumente(NummernRegelWerte regel, LocalDate tag, long erste) {
        if (regel.folgedokumenteUebernehmen()) {
            return vorgang(regel, tag, 0, erste);
        }
        return List.of(dokument(regel, AusgangsGeschaeftsDokumentTyp.ANGEBOT, tag, erste),
                dokument(regel, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, tag, erste + 1),
                dokument(regel, AusgangsGeschaeftsDokumentTyp.RECHNUNG, tag, erste + 2));
    }

    private Beispiel dokument(NummernRegelWerte regel, AusgangsGeschaeftsDokumentTyp typ, LocalDate tag, long zahl) {
        return new Beispiel(NummernTexte.typ(typ), nummer(regel, regel.praefix(typ), tag, KUNDE, 0, zahl));
    }

    /** Ein ganzer Vorgang: alle Dokumente mit derselben Zahl, die zweite Teilrechnung mit Endung. */
    private List<Beispiel> vorgang(NummernRegelWerte regel, LocalDate tag, long kundenzahl, long zahl) {
        List<Beispiel> beispiele = new ArrayList<>();
        for (AusgangsGeschaeftsDokumentTyp typ : List.of(AusgangsGeschaeftsDokumentTyp.ANGEBOT,
                AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, AusgangsGeschaeftsDokumentTyp.RECHNUNG,
                AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG)) {
            beispiele.add(new Beispiel(NummernTexte.typ(typ), nummer(regel, regel.praefix(typ), tag, KUNDE, kundenzahl, zahl)));
        }
        beispiele.add(new Beispiel("Zweite Teilrechnung", beispiele.getLast().nummer() + "-2"));
        return beispiele;
    }

    private List<Beispiel> jeKunde(NummernRegelWerte regel, LocalDate tag) {
        long kundenzahl = regel.zerlegtesMuster().hatKundeImJahr()
                ? kundenzahlen.naechsteFreie(regel.bereich(), tag.getYear()) : 0;
        long erste = regel.ersteZahl();
        boolean dokument = regel.bereich() == NummernBereich.DOKUMENT;
        String praefix = dokument ? regel.praefix(AusgangsGeschaeftsDokumentTyp.ANGEBOT) : regel.praefix();
        String sache = dokument ? "Angebot" : sache(regel.bereich());
        String artikel = dokument ? "Erstes " : maennlich(regel) ? "Erster " : "Erste ";
        String zweites = dokument ? "Zweites " : maennlich(regel) ? "Zweiter " : "Zweite ";
        List<Beispiel> beispiele = new ArrayList<>();
        if (regel.folgedokumenteUebernehmen()) {
            beispiele.addAll(vorgang(regel, tag, kundenzahl, erste));
        } else {
            beispiele.add(new Beispiel(artikel + sache + " eines Kunden", nummer(regel, praefix, tag, KUNDE, kundenzahl, erste)));
        }
        beispiele.add(new Beispiel(zweites + sache + " desselben Kunden",
                nummer(regel, praefix, tag, KUNDE, kundenzahl, erste + 1)));
        beispiele.add(new Beispiel(artikel + sache + " eines anderen Kunden",
                nummer(regel, praefix, tag, ANDERER_KUNDE, kundenzahl + 1, erste)));
        return beispiele;
    }

    private Optional<MusterNummern.Treffer> freie(NummernRegelWerte regel, LocalDate tag, long start) {
        NummernMuster muster = regel.zerlegtesMuster();
        // Mit Kundennummer im Muster hängt „vergeben“ am echten Kunden, die Zahl selbst ist frei
        Predicate<String> belegt = muster.hatKundennummer() ? basis -> false : vergebene.nach(regel);
        return musterNummern.sucheFreie(muster, new NummernWerte(tag, KUNDE, 0, start), belegt);
    }

    private static String nummer(NummernRegelWerte regel, String praefix, LocalDate tag, String kundennummer,
            long kundenzahl, long zahl) {
        return praefix + regel.zerlegtesMuster().fuelle(new NummernWerte(tag, kundennummer, kundenzahl, zahl)) + regel.suffix();
    }

    private static boolean maennlich(NummernRegelWerte regel) {
        return regel.bereich() == NummernBereich.AUFTRAG;
    }

    private static String sache(NummernBereich bereich) {
        return bereich == NummernBereich.AUFTRAG ? "Auftrag" : "Anfrage";
    }
}
