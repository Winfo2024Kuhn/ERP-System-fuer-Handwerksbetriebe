package org.example.kalkulationsprogramm.service;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungBelegDateien;
import org.example.kalkulationsprogramm.service.fassung.FassungsVergleich;
import org.example.kalkulationsprogramm.service.fassung.NummernPruefung;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Ein ausgelesener E-Mail-Anhang, dessen Nummer es beim Lieferanten schon gibt: Entweder ergänzt er den vorhandenen
 * Beleg (PDF oder XML kommt später) oder er ist ein Doppel. Geänderte Angebote und Auftragsbestätigungen sind keins
 * von beidem, sie werden ein eigenes Dokument ({@link NummernPruefung}).
 */
@Slf4j
@Component
@RequiredArgsConstructor
class EmailBelegDoppel {

    private final NummernPruefung nummernPruefung;
    private final ERechnungBelegDateien belegDateien;
    private final LieferantDokumentRepository dokumentRepository;
    private final BelegZuordnungService belegZuordnungService;

    /** @param ergaenzt der vorhandene Beleg, dem eine Datei fehlte; {@code null} = reines Doppel */
    record Treffer(LieferantDokument ergaenzt) {
    }

    /** @return leer, wenn der Anhang ein neues Papier ist */
    Optional<Treffer> finde(Long lieferantId, LieferantGeschaeftsdokument gelesen, EmailAttachment anzeige,
            EmailAttachment metadaten) {
        if (gelesen == null || !nummernPruefung.istVergeben(lieferantId, gelesen.getDokumentNummer(),
                FassungsVergleich.Stand.von(erkannterTyp(gelesen), gelesen, gelesen.getAusgelesenePositionen()))) {
            return Optional.empty();
        }
        // PDF kommt später: Zeigt der vorhandene Beleg nur die Lesefassung der XML, wird dieses PDF seine Anzeige-Datei.
        LieferantDokument ergaenzt = EmailAttachmentProcessingService.isPdf(anzeige)
                ? belegDateien.ersetzeLesefassung(lieferantId, gelesen.getDokumentNummer(), gelesen.getDetectedTyp(),
                        anzeige.getStoredFilename(), anzeige.getOriginalFilename()).orElse(null)
                : null;
        // XML kommt später: Hat der vorhandene Beleg noch keine Original-XML, wird sie dort vermerkt.
        // Anzeige und Geschäftsdaten bleiben.
        if (ergaenzt == null && EmailAttachmentProcessingService.isXml(metadaten)) {
            ergaenzt = belegDateien.vermerkeSpaetereXml(lieferantId, gelesen.getDokumentNummer(),
                    gelesen.getDetectedTyp(), metadaten.getStoredFilename()).orElse(null);
        }
        if (ergaenzt != null) {
            dokumentRepository.save(ergaenzt);
            // Neu einordnen: PDF oder XML kam dazu, ein neues PDF nennt vielleicht die Auftragsnummer
            belegZuordnungService.ordneEin(ergaenzt);
        } else {
            log.info("Duplikat erkannt: Dokumentnummer existiert bereits bei Lieferant {}. Überspringe.", lieferantId);
        }
        return Optional.of(new Treffer(ergaenzt));
    }

    /** Art laut KI, sonst laut Nummer; {@code null}, wenn beides nichts hergibt. */
    private static LieferantDokumentTyp erkannterTyp(LieferantGeschaeftsdokument daten) {
        if (daten.getDetectedTyp() != null) {
            return daten.getDetectedTyp();
        }
        LieferantDokumentTyp ausNummer = typAusNummer(daten.getDokumentNummer());
        return ausNummer == LieferantDokumentTyp.SONSTIG ? null : ausNummer;
    }

    /** Art nach dem Anfang der Nummer („AB-1184“), sonst {@code SONSTIG}. */
    static LieferantDokumentTyp typAusNummer(String nummer) {
        if (nummer == null) {
            return LieferantDokumentTyp.SONSTIG;
        }
        String upper = nummer.toUpperCase();
        if (upper.startsWith("RE") || upper.contains("RECHNUNG")) {
            return LieferantDokumentTyp.RECHNUNG;
        }
        if (upper.startsWith("AB") || upper.contains("AUFTRAGS")) {
            return LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG;
        }
        if (upper.startsWith("LS") || upper.contains("LIEFER")) {
            return LieferantDokumentTyp.LIEFERSCHEIN;
        }
        if (upper.startsWith("AN") || upper.contains("ANGEBOT")) {
            return LieferantDokumentTyp.ANGEBOT;
        }
        if (upper.startsWith("GS") || upper.contains("GUTSCHRIFT")) {
            return LieferantDokumentTyp.GUTSCHRIFT;
        }
        return LieferantDokumentTyp.SONSTIG;
    }
}
