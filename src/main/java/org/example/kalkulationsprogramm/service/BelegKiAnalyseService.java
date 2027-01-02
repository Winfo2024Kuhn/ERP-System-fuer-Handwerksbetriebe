package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.ScanAblehnung;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.beleg.BelegKette;
import org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentVorschau;
import org.example.kalkulationsprogramm.service.scan.LieferantVorschlaege;
import org.example.kalkulationsprogramm.service.scan.ScanAnnahme;
import org.example.kalkulationsprogramm.service.scan.ScanAnnahme.Entscheidung;
import org.example.kalkulationsprogramm.service.scan.ScanArt;
import org.example.kalkulationsprogramm.util.MwstSatz;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;

/**
 * Asynchrone Belegextraktion via {@link DokumentVorschau}.
 *
 * Wird von BelegUpload nach erfolgreichem Upload aufgerufen. Befüllt
 * Geschäftsdaten + KI-Vorschlag-Felder am Beleg. Der Mitarbeiter am Handy
 * scannt währenddessen schon den nächsten Beleg — diese Methode darf den
 * Upload-Request nicht blockieren.
 *
 * <p>Gelesen wird nur, was noch niemand geprüft, verworfen oder am PC gespeichert hat. Während die KI das Bild liest,
 * ist der Beleg nicht gesperrt. Speichert in dieser Zeit ein Mensch, gilt sein
 * Stand: Die gelesenen Werte verfallen, und der Beleg ist sofort von Hand ausfüllbar ({@link #beendeLesen}).
 * Beim anschließenden Konto-Vorschlag kann die Zeile schon gesperrt sein: Eine Abfrage auf die Beleg-Tabelle schreibt
 * die offenen Änderungen vorher weg. Wer dann speichert, wartet bis zum Ende der Transaktion.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BelegKiAnalyseService {

    private static final String NICHT_GESPEICHERT = "Die gelesenen Werte wurden nicht übernommen, meist weil der Beleg "
            + "gleichzeitig geändert wurde. Bitte trage Fehlendes von Hand ein.";

    /** Auch ohne eingerichtete KI; technische Gründe stehen nur im Log. */
    private static final String NICHT_AUSGELESEN =
            "Der Beleg ließ sich nicht automatisch auslesen. Bitte trage die Angaben von Hand ein.";

    private final BelegRepository belegRepository;
    private final LieferantenRepository lieferantenRepository;
    private final DokumentVorschau dokumentVorschau;
    private final BelegKette belegKette;
    private final BelegKiKostenkontoService kostenkontoService;
    private final BelegSplitService belegSplitService;
    private final BelegAuditService auditService;
    private final ObjectMapper objectMapper;
    private final BelegPositionenLeser positionenLeser;
    private final ScanAnnahme scanAnnahme;
    private final TransactionTemplate transaktion;

    @Value("${upload.path:uploads}")
    private String uploadPath;

    /** Liest den Beleg genau einmal aus. Danach wartet er in keinem Fall mehr auf die KI. */
    @Async
    public void analysiereBelegAsync(Long belegId) {
        try {
            transaktion.executeWithoutResult(s -> analysiere(belegId));
        } catch (RuntimeException e) {
            log.warn("KI-Ergebnis fuer Beleg {} nicht gespeichert: {}", belegId, e.getClass().getSimpleName());
            beendeLesen(belegId);
        }
    }

    /**
     * Das Ergebnis ließ sich nicht speichern, meist wegen des Versionszählers ({@code @Version}). Hier werden bewusst
     * keine gelesenen Werte nachgetragen, auch nicht in leere Felder: Mit Lieferant steht der Beleg schon in der
     * Bestellkette, und Art, Rechte und Doppel wären gegen den neuen Stand noch einmal zu prüfen. Klappt auch das
     * nicht, setzt eine einzelne Anweisung nur den Status, ohne Versionszähler.
     */
    private void beendeLesen(Long belegId) {
        try {
            transaktion.executeWithoutResult(s -> belegRepository.findByIdZumAendern(belegId)
                    .filter(beleg -> beleg.getKiAnalyseStatus() != null && beleg.getKiAnalyseStatus().istOffen())
                    .ifPresent(beleg -> {
                        beleg.setKiAnalyseStatus(BelegKiAnalyseStatus.FAILED);
                        beleg.setKiFehlerText(NICHT_GESPEICHERT);
                        belegRepository.save(beleg);
                    }));
        } catch (RuntimeException e) {
            log.warn("Lesen von Beleg {} im zweiten Versuch nicht beendet: {}", belegId, e.getClass().getSimpleName());
            transaktion.executeWithoutResult(s -> belegRepository.beendeOffenesLesen(belegId, NICHT_GESPEICHERT));
        }
    }

    private void analysiere(Long belegId) {
        Beleg beleg = belegRepository.findById(belegId).orElse(null);
        if (beleg == null) {
            log.warn("KI-Analyse: Beleg {} nicht gefunden", belegId);
            return;
        }
        if (beleg.getKiAnalyseStatus() == null || !beleg.getKiAnalyseStatus().istOffen()) {
            return; // schon gelesen, oder ein Mensch hat am PC gespeichert
        }
        if (beleg.getStatus() != BelegStatus.NEU) {
            beleg.setKiAnalyseStatus(BelegKiAnalyseStatus.DONE);
            belegRepository.save(beleg);
            return;
        }
        beleg.setKiAnalyseStatus(BelegKiAnalyseStatus.LAEUFT);
        belegRepository.save(beleg);

        try {
            Path datei = Path.of(uploadPath, "belege", beleg.getGespeicherterDateiname());
            var ergebnis = dokumentVorschau.analyzeFile(datei, beleg.getOriginalDateiname());
            if (ergebnis == null) {
                schliesseOhneLesungAb(beleg);
                return;
            }
            uebernehmeLesung(beleg, ergebnis);
            // Vor Kontierung und Lieferanten-Dokument: Ein nicht erlaubter Scan loest beides nicht aus.
            Entscheidung entscheidung = scanAnnahme.entscheide(beleg, ergebnis.getDokumentTyp());
            if (entscheidung == Entscheidung.NICHT_ERLAUBT) {
                nimmNichtAn(beleg);
                return;
            }
            liesPositionenBeiAufteilung(beleg, datei);
            if (entscheidung == Entscheidung.ANGENOMMEN) {
                schlageKontierungVor(beleg);
            }
            belegRepository.save(beleg);

            // Das automatische Auslesen schreibt Datum, Betrag, Steuersatz und
            // Beschreibung an den Beleg. Auch das ist eine Aenderung an einer
            // Buchhaltungs-Aufzeichnung und gehoert ins Protokoll -- sonst
            // stuende dort nur der leere Beleg von direkt nach dem Upload und
            // niemand koennte spaeter nachvollziehen, welche Werte von der
            // Maschine kamen und welche der Buchhalter selbst gesetzt hat.
            auditService.protokolliereAenderung(beleg, beleg.getUploadedBy(),
                    "Werte automatisch vom Belegbild ausgelesen", null);
            if (entscheidung == Entscheidung.ANGENOMMEN) {
                legeInKetteAb(beleg, ergebnis);
            }
        } catch (OptimisticLockingFailureException e) {
            throw e; // Ein Mensch hat gespeichert; in dieser Transaktion geht nichts mehr.
        } catch (Exception e) {
            // Nur die Fehlerart: Die Meldung kann Pfad und Dateinamen nennen.
            log.error("KI-Analyse fuer Beleg {} fehlgeschlagen: {}", belegId, e.getClass().getSimpleName());
            schliesseOhneLesungAb(beleg);
        }
    }

    /** Werte der KI an den Beleg schreiben (alle nullable, das Büro korrigiert sie beim Prüfen). Die Art fehlt hier. */
    private void uebernehmeLesung(Beleg beleg, LieferantDokumentDto.AnalyzeResponse ergebnis) {
        beleg.setBelegNummer(ergebnis.getDokumentNummer());
        beleg.setBelegDatum(ergebnis.getDokumentDatum());
        beleg.setBetragNetto(ergebnis.getBetragNetto());
        beleg.setBetragBrutto(ergebnis.getBetragBrutto());
        beleg.setMwstSatz(MwstSatz.alsProzent(ergebnis.getMwstSatz())); // KI liefert 0.19
        beleg.setZahlungsart(ZahlungsartMapper.zuStammdaten(ergebnis.getZahlungsart()));

        // Unveraenderte KI-Lesung getrennt von den korrigierbaren Geschaeftsdaten sichern.
        beleg.setKiZahlungsart(ergebnis.getZahlungsart());
        beleg.setKiBelegdatum(ergebnis.getDokumentDatum());
        beleg.setKiBetragBrutto(ergebnis.getBetragBrutto());
        if (ergebnis.getAiConfidence() != null) {
            beleg.setKiConfidence(BigDecimal.valueOf(ergebnis.getAiConfidence()).setScale(2, RoundingMode.HALF_UP));
        }
        uebernehmeLieferant(beleg, ergebnis.getLieferantName());

        // "Wo gezahlt" (BelegKategorie) aus der erkannten Zahlungsart ableiten,
        // solange der Buchhalter noch nichts vorgegeben hat. Karte/Lastschrift/
        // PayPal/Ueberweisung gehen ueber die Bank- oder Kreditkarten-Kategorie,
        // Bargeld geht in die Kasse. Damit verschwindet die Doppel-Eingabe
        // "Wo gezahlt" + "Zahlungsart" im Validier-Dialog.
        if (beleg.getBelegKategorie() == null
                || beleg.getBelegKategorie() == BelegKategorie.UNZUGEORDNET) {
            BelegKategorie abgeleitet = ZahlungsartMapper.zuKategorie(beleg.getZahlungsart(), true);
            if (abgeleitet != null) {
                beleg.setBelegKategorie(abgeleitet);
            }
        }

        // Komplettes Extraktions-JSON für Debug / spätere Re-Analyse
        try {
            beleg.setKiExtraktionJson(objectMapper.writeValueAsString(ergebnis));
        } catch (Exception ignored) {
            // Nicht kritisch — Hauptfelder sind bereits gesetzt
        }
        beleg.setKiAnalyseStatus(BelegKiAnalyseStatus.DONE);
        beleg.setKiFehlerText(null);
    }

    private void uebernehmeLieferant(Beleg beleg, String gelesen) {
        if (gelesen == null || gelesen.isBlank()) {
            return;
        }
        // Einen noch nicht zugeordneten Lieferanten aus den aktiven Stammdaten ergaenzen.
        if (beleg.getLieferant() == null) {
            LieferantVorschlaege.eindeutig(gelesen, lieferantenRepository).ifPresent(beleg::setLieferant);
        }
        // Immer die reine KI-Lesung sichern, damit Abweichungen vom am Handy
        // gewaehlten Lieferanten bei der Pruefung sichtbar bleiben.
        beleg.setKiVorgeschlagenerLieferant(gelesen.trim());
    }

    /**
     * Die KI ist abgeschaltet oder gescheitert. Das Bild bleibt. Steht die Art trotzdem fest (mitgeschickt oder die
     * einzige erlaubte), geht der Beleg mit bekanntem Lieferanten normal weiter.
     */
    private void schliesseOhneLesungAb(Beleg beleg) {
        beleg.setKiAnalyseStatus(BelegKiAnalyseStatus.FAILED);
        beleg.setKiFehlerText(NICHT_AUSGELESEN);
        LieferantDokumentTyp vorher = beleg.getDokumentTyp();
        Entscheidung entscheidung = scanAnnahme.entscheide(beleg, null);
        if (entscheidung == Entscheidung.NICHT_ERLAUBT) {
            nimmNichtAn(beleg);
            return;
        }
        belegRepository.save(beleg);
        if (entscheidung == Entscheidung.ANGENOMMEN) {
            if (vorher == null) {
                auditService.protokolliereAenderung(beleg, beleg.getUploadedBy(),
                        "Nicht automatisch ausgelesen, Art des Belegs laut Scan-Rechten: " + beleg.getDokumentTyp(), null);
            }
            legeInKetteAb(beleg, null);
        }
    }

    /**
     * Diese Art darf der Mitarbeiter nicht scannen: Der Beleg wird verworfen und bleibt mit Datei und Grund im
     * Protokoll. Am Handy steht er mit einer Meldung ({@code ScanStand.NICHT_ERLAUBT}).
     */
    private void nimmNichtAn(Beleg beleg) {
        beleg.setStatus(BelegStatus.VERWORFEN);
        beleg.setScanAblehnung(ScanAblehnung.OFFEN);
        belegRepository.save(beleg);
        auditService.protokolliereVerwerfen(beleg, beleg.getUploadedBy(), "Scan automatisch nicht angenommen: "
                + ScanArt.von(beleg.getDokumentTyp()).mehrzahl() + " darf der Mitarbeiter nicht scannen", null);
    }

    /** Mischbon mit privatem Anteil: die Posten zum Anhaken. Ohne sie bleibt der Beleg trotzdem ausgelesen. */
    private void liesPositionenBeiAufteilung(Beleg beleg, Path datei) {
        if (beleg.getAufteilungsModus() != BelegAufteilungsModus.TEILWEISE) {
            return;
        }
        try {
            positionenLeser.lies(datei, beleg.getMimeType()).filter(positionen -> !positionen.isEmpty())
                    .ifPresent(positionen -> belegSplitService.speicherePositionen(beleg, positionen));
        } catch (Exception e) {
            log.warn("Positions-Extraktion fuer Beleg {} fehlgeschlagen: {}", beleg.getId(),
                    e.getClass().getSimpleName());
        }
    }

    /**
     * KI-Agent fuer Kostenstelle + Sachkonto: liest die im System angelegten Optionen aus der Datenbank und schlaegt
     * die passende Zuordnung vor. Das Sachkonto traegt er bei sehr hoher Sicherheit selbst ein, die Kostenstelle
     * bleibt immer ein Vorschlag. Ein Fehler hier darf die Beleg-Extraktion nicht zurueckdrehen.
     */
    private void schlageKontierungVor(Beleg beleg) {
        try {
            kostenkontoService.klassifiziereBeleg(beleg);
        } catch (Exception e) {
            log.warn("Kostenkonto-Klassifizierung fuer Beleg {} fehlgeschlagen: {}", beleg.getId(), e.getMessage());
        }
    }

    /**
     * Ist ein Lieferant vorhanden (per Mobile-Auswahl oder Namens-Match), entsteht das Lieferanten-Dokument in der
     * Bestellkette, wie bei einer E-Mail (Regeln: {@link BelegKette}). Datei und Vorschau bleiben am Beleg. Scheitert
     * das (z. B. Duplikat), bleibt der Beleg, wie er ist; das Buero arbeitet von Hand nach.
     */
    private void legeInKetteAb(Beleg beleg, LieferantDokumentDto.AnalyzeResponse ergebnis) {
        try {
            // Erst jetzt sperren, nicht während des KI-Aufrufs: Der Nachlauf oder das Prüf-Fenster könnten
            // gerade dasselbe Dokument anlegen.
            belegRepository.findByIdZumAendern(beleg.getId());
            belegKette.nachAuslesung(beleg, ergebnis);
        } catch (Exception e) {
            log.warn("Auto-Erzeugung Eingangsrechnung fuer Beleg {} fehlgeschlagen: {}",
                    beleg.getId(), e.getMessage());
        }
    }
}
