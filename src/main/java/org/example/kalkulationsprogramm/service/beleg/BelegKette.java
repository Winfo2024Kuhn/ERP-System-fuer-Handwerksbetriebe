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
 * Hält Beleg und Bestellkette zusammen: Ein Beleg mit Lieferant steht als Lieferanten-Dokument in der Kette, genau wie
 * ein Dokument aus einer E-Mail; ohne Lieferant steht er unter „Belegkosten zuordnen“. Anlegen, Korrigieren und
 * Entfernen laufen in der Transaktion des Aufrufers (Beleg und Dokument werden zusammen gespeichert oder gar nicht).
 * Nur das Suchen der passenden Bestellung läuft danach ({@link BelegZuordnungService#ordneEin}).
 *
 * <p>Welche Belege dazugehören, steht in {@link KettenStand}.
 */
@Service
@RequiredArgsConstructor
public class BelegKette {

    private final LieferantDokumentRepository dokumente;
    private final DoppelSuche doppel;
    private final ScanDokumentAnlage anlage;
    private final ScanDokumentEntfernung entfernung;
    private final ScanDokumentSperren sperren;
    private final BelegKostenUmzug kostenUmzug;
    private final BelegZuordnungService zuordnung;
    private final BelegAuditService auditService;

    /**
     * Nach dem Auslesen: Ist ein Lieferant dran, entsteht das Lieferanten-Dokument. Gibt es schon eins zum Beleg oder
     * ist es ein Doppel (die Mail war schneller, siehe {@link DokumentMerkmale}), entsteht keins. Der Aufrufer hat den
     * Beleg gesperrt ({@code BelegRepository.findByIdZumAendern}).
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
        } else {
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
     * E-Mail, bleibt es mit seiner Zuordnung stehen und verliert nur die Verbindung zum Beleg.
     *
     * @return Satz für den Verlauf, mit allen entfernten Kostenstellen, Projekten und Beträgen; leer, wenn der Beleg kein Lieferanten-Dokument hat
     * @throws org.springframework.web.server.ResponseStatusException 409, siehe {@link ScanDokumentSperren}
     */
    public Optional<String> nimmBeiStornoHeraus(Beleg beleg) {
        return dokumente.findByBelegId(beleg.getId()).map(dokument -> {
            List<LieferantDokumentProjektAnteil> kosten = List.copyOf(dokument.getProjektAnteile());
            boolean entfernt = entfernung.entferneBeiStorno(dokument);
            List<LieferantDokumentProjektAnteil> weg = new ArrayList<>(entfernt ? kosten : List.of());
            weg.addAll(kostenUmzug.entferneAmBeleg(beleg));
            Optional<String> aufzaehlung = KostenAufzaehlung.von(weg);
            if (entfernt) {
                return "Aus den Bestellungen entfernt" + aufzaehlung
                        .map(text -> ", samt Zuordnung der Kosten: " + text).orElse("") + ".";
            }
            return "Verbindung zum Lieferanten-Dokument gelöst; es kam auch per E-Mail und bleibt stehen."
                    + aufzaehlung.map(text -> " Am Beleg entfernte Kosten: " + text + ".").orElse("");
        });
    }

    /** Wie {@link #nachAuslesung}, mit der beim Scannen gesicherten KI-Auslesung (Nachlauf für alte Belege). */
    Optional<LieferantDokument> uebernehmeAltbeleg(Beleg beleg) {
        return nachAuslesung(beleg, anlage.gespeicherteKiAuslesung(beleg));
    }

    /**
     * Zieht das Lieferanten-Dokument nach, nachdem der Beleg geändert wurde.
     *
     * @param vorher Stand des Belegs vor der Änderung
     * @param wahl   Zahlungsauswahl aus dem Prüf-Fenster oder {@code null}
     * @return was passiert ist; {@code null}, wenn der Beleg nicht in die Kette gehört
     * @throws org.springframework.web.server.ResponseStatusException 409, siehe {@link ScanDokumentSperren}
     */
    BelegUebernahme gleicheAb(Beleg beleg, KettenStand vorher, Zahlungswahl wahl, BelegAenderungen aenderungen) {
        KettenStand jetzt = KettenStand.von(beleg);
        LieferantDokument dokument = dokumente.findByBelegId(beleg.getId()).orElse(null);
        if (!jetzt.gehoertInKette()) {
            if (dokument != null) {
                nimmAusDerKette(beleg, dokument, vorher, jetzt, wahl, aenderungen);
            }
            return null;
        }
        if (dokument == null) {
            LieferantDokument vorhandenes = doppel.finde(DokumentMerkmale.von(jetzt), null).orElse(null);
            if (vorhandenes != null) {
                kostenUmzug.uebergibAnVorhandenes(beleg, vorhandenes, true, aenderungen);
                return BelegUebernahme.SCHON_VORHANDEN;
            }
            dokument = legeAn(beleg, jetzt, anlage.gespeicherteKiAuslesung(beleg), aenderungen);
            sperren.pruefeVerteilteKosten(dokument, vorher.netto(), vorher.brutto());
            return mitZahlung(beleg, dokument, wahl, aenderungen);
        }
        return korrigiere(beleg, dokument, vorher, jetzt, wahl, aenderungen);
    }

    /**
     * Lieferant und Art gehen immer mit, sonst liefen Beleg und Dokument auseinander. Die übrigen Werte bleiben
     * stehen, wenn die Rechnung gesperrt ist ({@link #werteGesperrt}).
     */
    private BelegUebernahme korrigiere(Beleg beleg, LieferantDokument dokument, KettenStand vorher, KettenStand jetzt,
                                       Zahlungswahl wahl, BelegAenderungen aenderungen) {
        boolean lieferantNeu = ScanDokumentAbgleich.lieferantWeichtAb(dokument, vorher, jetzt);
        boolean artNeu = ScanDokumentAbgleich.artWeichtAb(dokument, vorher, jetzt);
        LieferantDokumentTyp alteArt = dokument.getTyp();
        LieferantDokumentTyp neueArt = artNeu ? jetzt.typ() : alteArt;
        sperren.pruefeWechsel(dokument, lieferantNeu, neueArt);

        boolean gesperrt = werteGesperrt(dokument, vorher, neueArt, wahl);
        boolean nummerNeu = !gesperrt && ScanDokumentAbgleich.nummerWeichtAb(dokument, vorher, jetzt);
        LieferantDokument vorhandenes = !ScanDokumentAbgleich.merkmaleAendernSich(dokument, vorher, jetzt, gesperrt)
                ? null : doppel.finde(ScanDokumentAbgleich.merkmaleDanach(dokument, vorher, jetzt, gesperrt),
                        dokument.getId()).orElse(null);
        if (vorhandenes != null) {
            entfernung.entferneZugunsten(dokument, vorhandenes);
            kostenUmzug.uebergibAnVorhandenes(beleg, vorhandenes, alteArt == LieferantDokumentTyp.LIEFERSCHEIN,
                    aenderungen);
            return BelegUebernahme.SCHON_VORHANDEN;
        }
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
        boolean offen = KettenStand.istZahlbar(dokument.getTyp()) && dokument.getGeschaeftsdaten() != null
                && !Boolean.TRUE.equals(dokument.getGeschaeftsdaten().getBezahlt());
        return offen ? BelegUebernahme.OFFENE_POSTEN : BelegUebernahme.BESTELLUNGEN;
    }
}
