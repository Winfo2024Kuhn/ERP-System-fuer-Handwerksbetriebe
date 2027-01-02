package org.example.kalkulationsprogramm.service;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.GelesenesBankkonto;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.dokumentanalyse.AnalyseDateiZugriff;
import org.example.kalkulationsprogramm.service.dokumentanalyse.BelegPartnerAbgleich;
import org.example.kalkulationsprogramm.service.dokumentanalyse.BelegVerknuepfung;
import org.example.kalkulationsprogramm.service.dokumentanalyse.ERechnungDatenLeser;
import org.example.kalkulationsprogramm.service.dokumentanalyse.KiDokumentAnalyse;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungAbgleich;
import org.example.kalkulationsprogramm.service.offeneposten.FreigegebeneRechnungSperre;
import org.example.kalkulationsprogramm.service.preisuebernahme.PreisUebernahmeAnmeldung;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ablauf beim Auslesen von Lieferanten-Dokumenten: lesen, mit vorhandenen Belegen abgleichen, speichern,
 * verknüpfen. Die einzelnen Schritte liegen in {@code service/dokumentanalyse}.
 *
 * Reihenfolge der Datenextraktion:
 * 1. ZUGFeRD-PDF prüfen (strukturierte Daten eingebettet)
 * 2. XML-Datei prüfen (maschinenlesbar)
 * 3. Fallback: KI-Anbieter aus den Einstellungen für Texterkennung und Analyse
 *
 * <p>Die drei Einstiege zum Speichern bleiben zusammen in dieser Klasse: Sie rufen sich direkt auf, und
 * daran hängt, in welcher Transaktion gelesen und gespeichert wird.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DokumentAnalyseService {

    private final LieferantDokumentRepository dokumentRepository;
    private final LieferantGeschaeftsdokumentRepository lieferantGeschaeftsdokumentRepository;
    private final LieferantDokumentPositionService positionService;
    private final BankverbindungAbgleich bankverbindungAbgleich;
    private final AnalyseDateiZugriff dateiZugriff;
    private final ERechnungDatenLeser eRechnungLeser;
    private final KiDokumentAnalyse kiAnalyse;
    private final PreisUebernahmeAnmeldung preisAnmeldung;
    private final BelegPartnerAbgleich partnerAbgleich;
    private final BelegVerknuepfung verknuepfung;

    /**
     * Analysiert ein Dokument und erstellt automatisch LieferantGeschaeftsdokument.
     * 
     * Reihenfolge:
     * 1. ZUGFeRD-PDF prüfen
     * 2. XML-Datei prüfen
     * 3. Fallback: KI-Anbieter aus den Einstellungen
     */
    @Transactional
    public LieferantGeschaeftsdokument analysiereDokument(LieferantDokument dokument) {
        return analysiereDokument(dokument, null);
    }

    /**
     * Re-analysiert ein Dokument anhand der ID in einer neuen Transaktion.
     * Wird für Batch-Reanalyse verwendet um Session-Konflikte zu vermeiden.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public LieferantGeschaeftsdokument reanalysiereDokumentById(Long dokumentId) {
        LieferantDokument dokument = dokumentRepository.findById(dokumentId).orElse(null);
        if (dokument == null) {
            log.warn("Dokument {} nicht gefunden für Re-Analyse", dokumentId);
            return null;
        }
        return analysiereDokument(dokument, null);
    }

    // REQUIRES_NEW: Jede Dokumentanalyse in eigener Transaktion → sofortiger Commit
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public LieferantGeschaeftsdokument analysiereDokument(LieferantDokument dokument, Path explicitPath) {
        LieferantGeschaeftsdokument ergebnis = liesUndSpeichere(dokument, explicitPath);
        if (ergebnis == null) {
            positionService.meldeAuslesenGescheitert(dokument.getId());
        }
        return ergebnis;
    }

    /** @return {@code null}, wenn das Auslesen ganz gescheitert ist */
    private LieferantGeschaeftsdokument liesUndSpeichere(LieferantDokument dokument, Path explicitPath) {
        try {
            // Bei REQUIRES_NEW müssen wir das Dokument frisch laden, da es sonst "detached"
            // ist
            LieferantDokument freshDokument = dokumentRepository.findById(dokument.getId()).orElse(null);
            if (freshDokument == null) {
                log.error("Dokument {} nicht gefunden!", dokument.getId());
                return null;
            }

            AnalyseDateiZugriff.Quelle quelle = dateiZugriff.findeQuelle(freshDokument, explicitPath);
            if (quelle == null) {
                return null;
            }
            Path dateiPfad = quelle.pfad();

            // 1. Prüfe auf ZUGFeRD-PDF oder XML
            LieferantGeschaeftsdokument geschaeftsdaten =
                    leseERechnung(freshDokument, dateiPfad, quelle.dateiname(), explicitPath != null);

            // 2. Falls keine strukturierten Daten, Fallback auf KI
            if (geschaeftsdaten == null) {
                log.info("Keine ZUGFeRD/XML-Daten gefunden, verwende KI-Analyse für Dokument {}",
                        freshDokument.getId());
                geschaeftsdaten = kiAnalyse.analysierePerKi(freshDokument, dateiPfad);
                preisAnmeldung.meldeAusKiErgebnis(freshDokument, geschaeftsdaten);
            }

            if (geschaeftsdaten == null) {
                log.warn("Konnte keine Metadaten extrahieren für Dokument {}", freshDokument.getId());
                return null;
            }
            var ausgelesenePositionen = geschaeftsdaten.getAusgelesenePositionen();

            // Gleicher Beleg schon da (z. B. PDF+XML-Paar derselben Rechnung)? Dann die
            // Daten abgleichen. Jedes Dokument behält dabei seine EIGENEN Geschäftsdaten:
            // die ID kommt per @MapsId vom Dokument, ein Umhängen auf fremde Daten würde
            // die eigenen per orphanRemoval löschen.
            LieferantGeschaeftsdokument partner =
                    partnerAbgleich.findePartnerMitGleicherNummer(freshDokument, geschaeftsdaten);
            List<AusgelesenePosition> partnerPositionen = null;
            // Eine freigegebene Rechnung ändert keine andere Datei (auch kein Upload mit gleicher Nummer).
            boolean verbesserePartner = partner != null && geschaeftsdaten.stammtAusERechnung()
                    && !FreigegebeneRechnungSperre.istFreigegeben(partner.getDokument());
            if (partner != null) {
                log.info("Dokumentnummer {} gibt es schon (ID={}). Gleiche die Daten ab.",
                        geschaeftsdaten.getDokumentNummer(), partner.getId());
                if (verbesserePartner) {
                    // ZUGFeRD/XML ist verlässlicher: der Partner bekommt die besseren Werte
                    BelegPartnerAbgleich.uebernimmKopfdaten(geschaeftsdaten, partner);
                    if (geschaeftsdaten.getAiConfidence() != null && (partner.getAiConfidence() == null
                            || geschaeftsdaten.getAiConfidence().compareTo(partner.getAiConfidence()) > 0)) {
                        partner.setAiConfidence(geschaeftsdaten.getAiConfidence());
                    }
                    if (!partner.stammtAusERechnung()) {
                        partnerPositionen = ausgelesenePositionen;
                    }
                } else if (!geschaeftsdaten.stammtAusERechnung() && partner.stammtAusERechnung()) {
                    // KI-Ergebnis: die Kopfdaten des strukturierten Partners haben Vorrang
                    BelegPartnerAbgleich.uebernimmKopfdaten(partner, geschaeftsdaten);
                }
            }

            // Nur ein KI-Ergebnis kennt sein Dokument noch nicht (der ZUGFeRD/XML-Zweig
            // setzt es); @MapsId braucht es für die ID.
            GelesenesBankkonto gelesenesKonto = geschaeftsdaten.getGelesenesBankkonto();
            if (geschaeftsdaten.getDokument() == null) {
                geschaeftsdaten = BelegPartnerAbgleich.bindeAnDokument(freshDokument, geschaeftsdaten);
                // Wurde das KI-Ergebnis verworfen, bleiben die bestehenden Positionen.
                ausgelesenePositionen = geschaeftsdaten.getAusgelesenePositionen();
            }

            legeTypFest(freshDokument, geschaeftsdaten);
            DokumentBetragsvorzeichen.normalisiereGutschrift(geschaeftsdaten, freshDokument.getTyp());
            // IBAN der Rechnung mit den Bankverbindungen des Lieferanten abgleichen (neu → unbestätigt).
            bankverbindungAbgleich.gleicheAb(geschaeftsdaten, freshDokument, gelesenesKonto);
            // PDF+XML-Paar: der KI-Partner zeigt auf das Konto aus der verlässlicheren E-Rechnung.
            if (verbesserePartner && geschaeftsdaten.getBankverbindung() != null) {
                partner.setBankverbindung(geschaeftsdaten.getBankverbindung());
            }

            // Automatische Verknüpfung
            verknuepfung.automatischeVerknuepfung(freshDokument, geschaeftsdaten);

            // WICHTIG: Bei @MapsId funktioniert Cascade NICHT von Parent zu Child!
            // Das Child (geschaeftsdaten) muss ZUERST explizit gespeichert werden.
            // geschaeftsdaten.dokument ist gesetzt (ZUGFeRD/XML-Zweig oder bindeAnDokument).
            LieferantGeschaeftsdokument savedGeschaeftsdaten = lieferantGeschaeftsdokumentRepository
                    .saveAndFlush(geschaeftsdaten);
            log.debug("LieferantGeschaeftsdokument gespeichert mit ID: {}", savedGeschaeftsdaten.getId());

            // Dann Dokument aktualisieren (referenziert jetzt das gespeicherte
            // geschaeftsdaten)
            freshDokument.setGeschaeftsdaten(savedGeschaeftsdaten);
            dokumentRepository.saveAndFlush(freshDokument);

            // Positionen erst jetzt: sie brauchen die ID der Geschaeftsdaten (@MapsId)
            // und den endgueltigen Typ. Formulare/SONSTIG bekommen keine.
            positionService.ersetzePositionen(savedGeschaeftsdaten, freshDokument.getTyp(), ausgelesenePositionen);
            if (verbesserePartner) {
                partnerAbgleich.speichereVerbessertenPartner(partner, freshDokument.getTyp(), partnerPositionen);
            }

            log.info("Dokument {} analysiert: Nr. {} (Quelle: {}, Confidence: {})",
                    freshDokument.getId(),
                    geschaeftsdaten.getDokumentNummer() != null ? geschaeftsdaten.getDokumentNummer() : "nicht erkannt",
                    geschaeftsdaten.getAiRawJson() != null ? "KI" : "ZUGFeRD/XML",
                    geschaeftsdaten.getAiConfidence());

            // Nachträgliche Verknüpfung in beide Richtungen (z. B. Angebot nach der AB)
            verknuepfung.performRelink(freshDokument);

            return savedGeschaeftsdaten;

        } catch (Exception e) {
            // Nur ID und Fehlerart: Datei-Fehler nennen Serverpfad und Dateinamen.
            log.error("Fehler bei Dokumentanalyse für Dokument {}: {}", dokument.getId(),
                    e.getClass().getSimpleName());
            return null;
        }
    }

    /** ZUGFeRD-PDF oder XML (XRechnung, ZUGFeRD-XML); {@code null}, wenn die Datei keine Rechnungsdaten enthält. */
    private LieferantGeschaeftsdokument leseERechnung(LieferantDokument dokument, Path dateiPfad, String dateiname,
            boolean tempDateienErlaubt) throws IOException {
        if (dateiname == null) {
            return null;
        }
        String lower = dateiname.toLowerCase();
        if (lower.endsWith(".pdf")) {
            return eRechnungLeser.versucheZugferdExtraktion(dateiPfad, dateiname, dokument);
        }
        if (lower.endsWith(".xml")) {
            return eRechnungLeser.versucheXmlExtraktion(
                    dateiZugriff.leseXmlDateiSicher(dateiPfad, tempDateienErlaubt), dokument);
        }
        return null;
    }

    private static void legeTypFest(LieferantDokument dokument, LieferantGeschaeftsdokument geschaeftsdaten) {
        // Erkannter Belegtyp hat Vorrang vor der bloßen Nummernheuristik.
        // Einen bereits festgelegten fachlichen Typ bei Reanalyse beibehalten.
        if (dokument.getTyp() == null || dokument.getTyp() == LieferantDokumentTyp.SONSTIG) {
            LieferantDokumentTyp erkannterTyp = geschaeftsdaten.getDetectedTyp();
            if (erkannterTyp == null) {
                erkannterTyp = erkenneTypAusNummer(geschaeftsdaten.getDokumentNummer());
            }
            if (erkannterTyp != null) {
                dokument.setTyp(erkannterTyp);
            }
        }
    }

    private static LieferantDokumentTyp erkenneTypAusNummer(String nummer) {
        if (nummer == null)
            return null;
        String upper = nummer.toUpperCase();

        if (upper.startsWith("RE") || upper.contains("RECHNUNG"))
            return LieferantDokumentTyp.RECHNUNG;
        if (upper.startsWith("AB") || upper.contains("AUFTRAGS"))
            return LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG;
        if (upper.startsWith("LS") || upper.contains("LIEFER"))
            return LieferantDokumentTyp.LIEFERSCHEIN;
        if (upper.startsWith("AN") || upper.contains("ANGEBOT"))
            return LieferantDokumentTyp.ANGEBOT;

        return null;
    }

    /**
     * Führt die Analyse durch und gibt das Ergebnis zurück, OHNE Änderungen in der
     * DB zu speichern.
     * Nutzt ZUGFeRD oder KI.
     */
    public LieferantGeschaeftsdokument analyzeAndReturnData(Path dateiPfad, String originalDateiname) {
        try {
            dateiPfad = dateiZugriff.validiereAnalyseDateiPfad(dateiPfad, true);
            String lower = originalDateiname != null ? originalDateiname.toLowerCase() : "";

            // 1. ZUGFeRD (nur PDFs - XML ist in PDF eingebettet)
            if (lower.endsWith(".pdf")) {
                LieferantGeschaeftsdokument zugferd =
                        eRechnungLeser.versucheZugferdExtraktion(dateiPfad, originalDateiname, null);
                if (zugferd != null)
                    return zugferd;
            }

            // 2. Standalone XML (XRechnung, ZUGFeRD-XML)
            if (lower.endsWith(".xml")) {
                LieferantGeschaeftsdokument xmlResult = eRechnungLeser.versucheXmlExtraktion(
                        dateiZugriff.leseXmlDateiSicher(dateiPfad, true),
                        null);
                if (xmlResult != null)
                    return xmlResult;
            }

            // 3. Fallback: KI-Analyse (für PDFs und Bilder)
            String mimeType = lower.endsWith(".xml") ? "application/xml" : AnalyseDateiZugriff.mimeTyp(lower);

            return kiAnalyse.analysierePerKi(dateiPfad, mimeType, null, true);

        } catch (Exception e) {
            log.error("Fehler bei analyzeAndReturnData: {}", e.getClass().getSimpleName());
            return null;
        }
    }
}
