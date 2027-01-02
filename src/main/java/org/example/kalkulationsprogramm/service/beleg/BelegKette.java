package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.service.BelegZuordnungService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Hält Beleg und Bestellkette zusammen: Eine Rechnung vom Lieferanten steht nach dem Prüfen als Lieferanten-Dokument
 * in der Kette, genau wie ein Dokument aus einer E-Mail; Lieferschein, Angebot, Auftragsbestätigung und Zeugnis
 * schon nach dem Auslesen. Kassenbons bleiben am Beleg. Anlegen, Korrigieren und Entfernen laufen in der Transaktion
 * des Aufrufers (Beleg und Dokument werden zusammen gespeichert oder gar nicht). Nur das Suchen der passenden
 * Bestellung läuft danach ({@link BelegZuordnungService#ordneEin}).
 *
 * <p>Welche Belege dazugehören und ab wann, steht in {@link KettenStand}. Ein vorhandenes Dokument bleibt, auch wenn
 * heute keins mehr entstünde.
 */
@Service
@RequiredArgsConstructor
public class BelegKette {

    private final LieferantDokumentRepository dokumente;
    private final DoppelSuche doppel;
    private final ScanDokumentAnlage anlage;
    private final ScanZahlstand zahlstand;
    private final ScanDokumentEntfernung entfernung;
    private final ScanDokumentSperren sperren;
    private final BelegKostenUmzug kostenUmzug;
    private final DoppelZahlung doppelZahlung;
    private final BelegZuordnungService zuordnung;
    private final BelegAuditService auditService;

    /**
     * Nach dem Auslesen: Lieferschein, Angebot, Auftragsbestätigung oder Zeugnis vom Lieferanten wird gleich zum
     * Lieferanten-Dokument, eine Rechnung erst nach dem Prüfen ({@link #gleicheAb}). Gibt es schon eins zum Beleg
     * oder ist es ein Doppel (die Mail war schneller, siehe {@link DokumentMerkmale}), entsteht keins. Der Aufrufer
     * hat den Beleg gesperrt ({@code BelegRepository.findByIdZumAendern}).
     */
    public Optional<LieferantDokument> nachAuslesung(Beleg beleg, LieferantDokumentDto.AnalyzeResponse ki) {
        KettenStand stand = KettenStand.von(beleg);
        if (!stand.gehoertInKette() || dokumente.findByBelegId(beleg.getId()).isPresent()) {
            return Optional.empty();
        }
        BelegAenderungen aenderungen = new BelegAenderungen();
        LieferantDokument vorhandenes = doppel.finde(DokumentMerkmale.von(stand), null).orElse(null);
        LieferantDokument neu = null;
        if (vorhandenes != null) {
            kostenUmzug.uebergibAnVorhandenes(beleg, vorhandenes, true, aenderungen);
        } else if (stand.darfEntstehen()) {
            neu = legeAn(beleg, stand, ki, aenderungen);
        }
        if (!aenderungen.leer()) {
            auditService.protokolliereAenderung(beleg, null, aenderungen.text(), null);
        }
        return Optional.ofNullable(neu);
    }

    /** Steht das Papier beim Lieferanten schon, ohne dass der Beleg selbst ein Dokument hat? */
    boolean istDoppel(Beleg beleg) {
        return dokumente.findByBelegId(beleg.getId()).isEmpty() && doppel.istDoppel(beleg);
    }

    /**
     * Vor dem Storno: Der Beleg verlässt die Bestellkette, seine Kosten zählen nicht mehr. Kam das Dokument auch per
     * E-Mail, bleibt es mit seiner Zuordnung stehen und verliert nur die Verbindung zum Beleg. Kosten direkt am
     * Beleg (Kassenbon, Ersatzbeleg) fallen weg. Eine Rechnung, die der Beleg nur wiederholt hat, behält ihren
     * Zahlstand ({@link DoppelZahlung}); der Satz weist darauf hin.
     *
     * @return Satz für den Verlauf, mit allen entfernten Kostenstellen, Projekten und Beträgen; leer, wenn nichts zu
     *         entfernen war
     * @throws org.springframework.web.server.ResponseStatusException 409, siehe {@link ScanDokumentSperren}
     */
    public Optional<String> nimmBeiStornoHeraus(Beleg beleg) {
        LieferantDokument dokument = dokumente.findByBelegId(beleg.getId()).orElse(null);
        if (dokument == null) {
            List<String> saetze = new ArrayList<>();
            KostenAufzaehlung.von(kostenUmzug.entferneAmBeleg(beleg))
                    .ifPresent(text -> saetze.add("Zuordnung der Kosten entfernt: " + text + "."));
            if (doppel.finde(beleg).filter(DoppelZahlung::istBezahlt).isPresent()) {
                saetze.add("Die Rechnung beim Lieferanten steht weiter auf bezahlt.");
            }
            return saetze.isEmpty() ? Optional.empty() : Optional.of(String.join(" ", saetze));
        }
        List<LieferantDokumentProjektAnteil> kosten = List.copyOf(dokument.getProjektAnteile());
        boolean entfernt = entfernung.entferneBeiStorno(dokument);
        List<LieferantDokumentProjektAnteil> weg = new ArrayList<>(entfernt ? kosten : List.of());
        weg.addAll(kostenUmzug.entferneAmBeleg(beleg));
        Optional<String> aufzaehlung = KostenAufzaehlung.von(weg);
        if (entfernt) {
            return Optional.of("Aus den Bestellungen entfernt" + aufzaehlung
                    .map(text -> ", samt Zuordnung der Kosten: " + text).orElse("") + ".");
        }
        return Optional.of("Verbindung zum Lieferanten-Dokument gelöst; es kam auch per E-Mail und bleibt stehen."
                + aufzaehlung.map(text -> " Am Beleg entfernte Kosten: " + text + ".").orElse(""));
    }

    /** Wie {@link #nachAuslesung}, mit der beim Scannen gesicherten KI-Auslesung (Nachlauf für alte, geprüfte Belege). */
    Optional<LieferantDokument> uebernehmeAltbeleg(Beleg beleg) {
        return nachAuslesung(beleg, zahlstand.gespeicherteKiAuslesung(beleg));
    }

    /**
     * Zieht das Lieferanten-Dokument nach, nachdem der Beleg geändert wurde.
     *
     * @param vorher Stand des Belegs vor der Änderung
     * @param wahl   Zahlungsauswahl aus dem Prüf-Fenster oder {@code null}
     * @return was passiert ist; {@code null}, wenn der Beleg nicht oder noch nicht in die Kette gehört
     * @throws org.springframework.web.server.ResponseStatusException 409, siehe {@link ScanDokumentSperren}
     */
    BelegUebernahme gleicheAb(Beleg beleg, KettenStand vorher, Zahlungswahl wahl, BelegAenderungen aenderungen) {
        BelegZahlstand.halteFest(beleg, wahl);
        KettenStand jetzt = KettenStand.von(beleg);
        kostenUmzug.rechneAmBelegNach(beleg, vorher);
        LieferantDokument dokument = dokumente.findByBelegId(beleg.getId()).orElse(null);
        if (dokument != null && jetzt.kassenbon() && !vorher.kassenbon() && KettenStand.traegtKosten(beleg)) {
            wirdKassenbon(beleg, dokument, aenderungen);
            return null;
        }
        if (!jetzt.gehoertInKette()) {
            if (dokument != null) {
                nimmAusDerKette(beleg, dokument, vorher, jetzt, wahl, aenderungen);
            }
            return null;
        }
        if (dokument == null) {
            LieferantDokument vorhandenes = doppel.finde(DokumentMerkmale.von(jetzt), null).orElse(null);
            if (vorhandenes != null) {
                doppelZahlung.sperre(vorhandenes);
                kostenUmzug.uebergibAnVorhandenes(beleg, vorhandenes, true, aenderungen);
                doppelZahlung.uebertrage(beleg, vorher, vorhandenes, null, aenderungen);
                return BelegUebernahme.SCHON_VORHANDEN;
            }
            if (!jetzt.darfEntstehen()) {
                return null;
            }
            dokument = legeAn(beleg, jetzt, zahlstand.gespeicherteKiAuslesung(beleg), aenderungen);
            sperren.pruefeVerteilteKosten(dokument, vorher.netto(), vorher.brutto());
            return mitZahlung(beleg, dokument, Zahlungswahl.gespeichert(beleg), aenderungen);
        }
        return korrigiere(beleg, dokument, vorher, jetzt, wahl, aenderungen);
    }

    /**
     * Lieferant und Art gehen immer mit, sonst liefen Beleg und Dokument auseinander. Die übrigen Werte bleiben
     * stehen, wenn die Rechnung gesperrt ist ({@link #werteGesperrt}). Ein geprüfter Beleg oder eine Korrektur macht
     * auch das Dokument zu einem von Hand geprüften.
     */
    private BelegUebernahme korrigiere(Beleg beleg, LieferantDokument dokument, KettenStand vorher, KettenStand jetzt,
                                       Zahlungswahl wahl, BelegAenderungen aenderungen) {
        LieferantDokument vorhandenes = sperreDoppel(dokument, vorher, jetzt, wahl);
        // Erst ab hier prüfen: Bis zur Sperre kann jemand anderes die Rechnung genehmigt oder zugeordnet haben.
        boolean lieferantNeu = ScanDokumentAbgleich.lieferantWeichtAb(dokument, vorher, jetzt);
        boolean artNeu = ScanDokumentAbgleich.artWeichtAb(dokument, vorher, jetzt);
        LieferantDokumentTyp alteArt = dokument.getTyp();
        LieferantDokumentTyp neueArt = artNeu ? jetzt.typ() : alteArt;
        sperren.pruefeWechsel(dokument, lieferantNeu, neueArt);

        boolean gesperrt = werteGesperrt(dokument, vorher, neueArt, wahl);
        boolean nummerNeu = !gesperrt && ScanDokumentAbgleich.nummerWeichtAb(dokument, vorher, jetzt);
        if (vorhandenes != null) {
            LieferantGeschaeftsdokument eigene = dokument.getGeschaeftsdaten();
            if (wahl == null && DoppelZahlung.istZahlbar(dokument)) {
                // Der Zahlstand stand bisher nur am eigenen Dokument.
                BelegZahlstand.halteFest(beleg, new Zahlungswahl(DoppelZahlung.istBezahlt(dokument),
                        eigene.getBezahltAm()));
            }
            entfernung.entferneZugunsten(dokument, vorhandenes);
            kostenUmzug.uebergibAnVorhandenes(beleg, vorhandenes, alteArt == LieferantDokumentTyp.LIEFERSCHEIN,
                    aenderungen);
            doppelZahlung.uebertrage(beleg, null, vorhandenes, eigene, aenderungen);
            return BelegUebernahme.SCHON_VORHANDEN;
        }
        boolean werteNeu = !gesperrt && ScanDokumentAbgleich.werteWeichenAb(dokument, vorher, jetzt);
        ScanDokumentAbgleich.uebertrageLieferantUndArt(dokument, vorher, jetzt);
        // Erst nach dem Wechsel der Art: Das andere Vorzeichen einer Gutschrift ist keine Abweichung.
        boolean nichtUebernommen = gesperrt && ScanDokumentAbgleich.werteWeichenAb(dokument, vorher, jetzt);
        if (!gesperrt) {
            LieferantGeschaeftsdokument daten = dokument.getGeschaeftsdaten();
            BigDecimal alterNetto = daten == null ? null : daten.getBetragNetto();
            BigDecimal alterBrutto = daten == null ? null : daten.getBetragBrutto();
            ScanDokumentAbgleich.uebertrageWerte(dokument, vorher, jetzt);
            sperren.pruefeVerteilteKosten(dokument, alterNetto, alterBrutto);
        }
        if (dokument.getGeschaeftsdaten() != null && (jetzt.geprueft() || lieferantNeu || artNeu || werteNeu)) {
            dokument.getGeschaeftsdaten().alsVonHandGeprueftMarkieren();
        }
        if (artNeu) {
            // Am Lieferschein zählen Kosten am Beleg, an jeder anderen Art am Dokument.
            kostenUmzug.zieheUm(beleg, dokument, alteArt == LieferantDokumentTyp.LIEFERSCHEIN, aenderungen);
            if (!KettenStand.istZahlbar(alteArt) && KettenStand.istZahlbar(neueArt)) {
                anlage.setzeZahlstand(beleg, dokument);
            }
        }
        if (lieferantNeu || artNeu) {
            ScanDokumentEntfernung.loeseKette(dokument);
            anlage.gleicheBankkontoErneutAb(beleg, dokument);
        }
        if (lieferantNeu || artNeu || nummerNeu) {
            zuordnung.ordneEin(dokument);
        }
        BelegUebernahme ergebnis = mitZahlung(beleg, dokument, wahl, aenderungen);
        return nichtUebernommen ? BelegUebernahme.UNVERAENDERT : ergebnis;
    }

    /**
     * Wiederholt das Dokument nach der Änderung ein anderes? Dann beide sperren, zusammen und mit neuestem Stand.
     * Danach noch einmal suchen: Mit dem neuen Stand kann die Rechnung gesperrt sein und ihre alte Nummer behalten.
     */
    private LieferantDokument sperreDoppel(LieferantDokument dokument, KettenStand vorher, KettenStand jetzt,
                                           Zahlungswahl wahl) {
        LieferantDokument vorhandenes = doppelDanach(dokument, vorher, jetzt, wahl);
        if (vorhandenes == null) {
            return null;
        }
        doppelZahlung.sperre(dokument, vorhandenes);
        return doppelDanach(dokument, vorher, jetzt, wahl);
    }

    private LieferantDokument doppelDanach(LieferantDokument dokument, KettenStand vorher, KettenStand jetzt,
                                           Zahlungswahl wahl) {
        LieferantDokumentTyp neueArt = ScanDokumentAbgleich.artWeichtAb(dokument, vorher, jetzt) ? jetzt.typ()
                : dokument.getTyp();
        boolean gesperrt = werteGesperrt(dokument, vorher, neueArt, wahl);
        return !ScanDokumentAbgleich.merkmaleAendernSich(dokument, vorher, jetzt, gesperrt) ? null
                : doppel.finde(ScanDokumentAbgleich.merkmaleDanach(dokument, vorher, jetzt, gesperrt),
                        dokument.getId()).orElse(null);
    }

    /** Nur was dieses Speichern aus der Kette nimmt; ältere Sonderfälle (z. B. nach einem Storno) bleiben stehen. */
    private void nimmAusDerKette(Beleg beleg, LieferantDokument dokument, KettenStand vorher, KettenStand jetzt,
                                 Zahlungswahl wahl, BelegAenderungen aenderungen) {
        boolean lieferantEntfernt = vorher.lieferant() != null && jetzt.lieferant() == null;
        if (vorher.gehoertInKette() || lieferantEntfernt) {
            entfernung.entferne(dokument);
            aenderungen.vermerke("Aus den Bestellungen entfernt");
        } else {
            mitZahlung(beleg, dokument, wahl, aenderungen);
        }
    }

    /** „Doch nur ein Kassenbon“: Das Dokument geht, seine Kosten ziehen an den Beleg um. */
    private void wirdKassenbon(Beleg beleg, LieferantDokument dokument, BelegAenderungen aenderungen) {
        boolean kostenAmDokument = dokument.getTyp() != LieferantDokumentTyp.LIEFERSCHEIN;
        List<LieferantDokumentProjektAnteil> kosten = List.copyOf(dokument.getProjektAnteile());
        if (!entfernung.entferneAlsKassenbon(dokument)) {
            aenderungen.vermerke("Verbindung zum Lieferanten-Dokument gelöst, es kam auch per E-Mail");
            return;
        }
        aenderungen.vermerke("Aus den Bestellungen entfernt");
        if (kostenAmDokument) {
            kostenUmzug.zieheZurueck(beleg, kosten, aenderungen);
        }
    }

    private LieferantDokument legeAn(Beleg beleg, KettenStand stand, LieferantDokumentDto.AnalyzeResponse ki,
                                     BelegAenderungen aenderungen) {
        LieferantDokument dokument = anlage.legeAn(beleg, stand, ki);
        kostenUmzug.zieheUm(beleg, dokument, true, aenderungen);
        zuordnung.ordneEin(dokument);
        return dokument;
    }

    /**
     * Betrag, Datum und Nummer einer genehmigten Rechnung ändern sich nicht mehr, die einer bezahlten nur bei der
     * ersten Prüfung des Belegs (sonst bliebe ein falsch gelesener Betrag stehen), oder wenn sie durch dieses
     * Speichern nicht mehr bezahlt ist („noch nicht bezahlt“ gewählt oder keine Rechnung mehr).
     */
    private static boolean werteGesperrt(LieferantDokument dokument, KettenStand vorher, LieferantDokumentTyp neueArt,
                                         Zahlungswahl wahl) {
        LieferantGeschaeftsdokument daten = dokument.getGeschaeftsdaten();
        if (daten == null) {
            return false;
        }
        boolean bleibtBezahlt = Boolean.TRUE.equals(daten.getBezahlt()) && KettenStand.istZahlbar(neueArt)
                && (wahl == null || wahl.bezahlt());
        return ScanDokumentSperren.istGenehmigt(dokument) || bleibtBezahlt && vorher.geprueft();
    }

    private static BelegUebernahme mitZahlung(Beleg beleg, LieferantDokument dokument, Zahlungswahl wahl,
                                              BelegAenderungen aenderungen) {
        if (wahl != null) {
            wahl.wendeAn(beleg, dokument, aenderungen);
        }
        BelegZahlstand.vergiss(beleg); // ab hier zählt nur der Zahlstand am eigenen Dokument
        boolean offen = KettenStand.istZahlbar(dokument.getTyp()) && dokument.getGeschaeftsdaten() != null
                && !Boolean.TRUE.equals(dokument.getGeschaeftsdaten().getBezahlt());
        return offen ? BelegUebernahme.OFFENE_POSTEN : BelegUebernahme.BESTELLUNGEN;
    }
}
