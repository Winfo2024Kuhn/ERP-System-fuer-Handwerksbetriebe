package org.example.kalkulationsprogramm.service.dokumentanalyse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.GelesenesBankkonto;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.BankkontoDto;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.AnalyzeResponse;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;
import org.example.kalkulationsprogramm.util.MwstSatz;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Macht aus der JSON-Antwort der KI die Vorschau beim Hochladen. Bewusst getrennt vom {@link KiAntwortLeser}:
 * Belegart, Datum und fehlende Angaben werden hier anders gedeutet als beim Speichern.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KiVorschauLeser {

    private final ObjectMapper objectMapper;

    AnalyzeResponse parseJsonToAnalyzeResponse(
            String jsonResponse) {
        try {
            var json = objectMapper.readTree(jsonResponse);

            var builder = AnalyzeResponse.builder();

            // Dokumenttyp
            String typStr = json.has("dokumentTyp") ? json.get("dokumentTyp").asString(null) : null;
            if (typStr != null) {
                typStr = typStr.replace(" (Kopie)", "").trim();
                try {
                    builder.dokumentTyp(LieferantDokumentTyp.valueOf(typStr));
                } catch (Exception e) {
                    builder.dokumentTyp(LieferantDokumentTyp.SONSTIG);
                }
            } else {
                builder.dokumentTyp(LieferantDokumentTyp.RECHNUNG);
            }

            // Dokumentnummer
            if (json.has("dokumentNummer") && !json.get("dokumentNummer").isNull()) {
                builder.dokumentNummer(LieferantDokumentAbgleich.bereinigeNummernfeld(json.get("dokumentNummer").asString("")));
            }

            // Datum
            LocalDate parsedDokumentDatum = null;
            if (json.has("dokumentDatum") && !json.get("dokumentDatum").isNull()) {
                parsedDokumentDatum = parseDateFlexibel(json.get("dokumentDatum").asString(""));
                if (parsedDokumentDatum != null) {
                    builder.dokumentDatum(parsedDokumentDatum);
                } else {
                    log.warn("Konnte dokumentDatum nicht parsen: '{}'", json.get("dokumentDatum").asString(""));
                }
            }

            // Beträge
            if (json.has("betragNetto") && !json.get("betragNetto").isNull()) {
                builder.betragNetto(new BigDecimal(json.get("betragNetto").asString("")));
            }
            if (json.has("betragBrutto") && !json.get("betragBrutto").isNull()) {
                builder.betragBrutto(new BigDecimal(json.get("betragBrutto").asString("")));
            }
            if (json.has("mwstSatz") && !json.get("mwstSatz").isNull()) {
                builder.mwstSatz(MwstSatz.alsAnteil(new BigDecimal(json.get("mwstSatz").asString(""))));
            }

            // Zahlungsziel
            LocalDate parsedZahlungsziel = null;
            if (json.has("zahlungsziel") && !json.get("zahlungsziel").isNull()) {
                String zahlungszielStr = json.get("zahlungsziel").asString("");
                parsedZahlungsziel = parseDateFlexibel(zahlungszielStr);
                if (parsedZahlungsziel != null) {
                    builder.zahlungsziel(parsedZahlungsziel);
                } else {
                    log.warn("Konnte zahlungsziel nicht parsen: '{}' – versuche Fallback über nettoTage", zahlungszielStr);
                }
            }

            // Referenzen
            if (json.has("bestellnummer") && !json.get("bestellnummer").isNull()) {
                builder.bestellnummer(LieferantDokumentAbgleich.bereinigeNummernfeld(json.get("bestellnummer").asString("")));
            }
            if (json.has("referenzNummer") && !json.get("referenzNummer").isNull()) {
                builder.referenzNummer(LieferantDokumentAbgleich.bereinigeNummernfeld(json.get("referenzNummer").asString("")));
            }

            // Skonto
            Integer parsedNettoTage = null;
            if (json.has("skontoTage") && !json.get("skontoTage").isNull()) {
                builder.skontoTage(json.get("skontoTage").asInt(0));
            }
            if (json.has("skontoProzent") && !json.get("skontoProzent").isNull()) {
                builder.skontoProzent(new BigDecimal(json.get("skontoProzent").asString("")));
            }
            if (json.has("nettoTage") && !json.get("nettoTage").isNull()) {
                parsedNettoTage = json.get("nettoTage").asInt(0);
                builder.nettoTage(parsedNettoTage);
            }

            // Fallback: zahlungsziel aus dokumentDatum + nettoTage berechnen
            if (parsedZahlungsziel == null && parsedDokumentDatum != null && parsedNettoTage != null && parsedNettoTage > 0) {
                parsedZahlungsziel = parsedDokumentDatum.plusDays(parsedNettoTage);
                builder.zahlungsziel(parsedZahlungsziel);
                log.info("Zahlungsziel per Fallback berechnet: {} + {} Tage = {}", parsedDokumentDatum, parsedNettoTage, parsedZahlungsziel);
            }

            // Bereits gezahlt
            if (json.has("bereitsGezahlt") && !json.get("bereitsGezahlt").isNull()) {
                // Unlesbares ist „nicht erkannt“, nicht „nicht bezahlt“
                builder.bereitsGezahlt(json.get("bereitsGezahlt").asBooleanOpt().orElse(null));
            }
            if (json.has("zahlungsart") && !json.get("zahlungsart").isNull()) {
                builder.zahlungsart(KiAntwortFelder.normalizeZahlungsart(json.get("zahlungsart").asString("")));
            }

            // Lieferantendaten
            if (json.has("lieferantName") && !json.get("lieferantName").isNull()) {
                builder.lieferantName(json.get("lieferantName").asString(""));
            }
            if (json.has("lieferantStrasse") && !json.get("lieferantStrasse").isNull()) {
                builder.lieferantStrasse(json.get("lieferantStrasse").asString(""));
            }
            if (json.has("lieferantPlz") && !json.get("lieferantPlz").isNull()) {
                builder.lieferantPlz(json.get("lieferantPlz").asString(""));
            }
            if (json.has("lieferantOrt") && !json.get("lieferantOrt").isNull()) {
                builder.lieferantOrt(json.get("lieferantOrt").asString(""));
            }

            // Confidence
            if (json.has("confidence") && !json.get("confidence").isNull()) {
                builder.aiConfidence(json.get("confidence").asDouble(0.0));
            } else {
                builder.aiConfidence(0.8);
            }

            builder.analyseQuelle("KI");
            builder.bankkonto(BankkontoDto.von(GelesenesBankkonto.vonWennIban(KiAntwortFelder.textOderNull(json, "iban"),
                    KiAntwortFelder.textOderNull(json, "bic"), KiAntwortFelder.textOderNull(json, "kontoinhaber"),
                    BankverbindungQuelle.KI)));

            builder.aiRawJson(jsonResponse);
            return builder.build();

        } catch (Exception e) {
            log.warn("Fehler beim Parsen der KI-Antwort (wird als manuelle Prüfung markiert): {}",
                    e.getClass().getSimpleName());
            return null;
        }
    }

    /**
     * Versucht ein Datum flexibel zu parsen (ISO, deutsches Format, Slash-Format).
     * Gibt null zurück wenn kein Format passt.
     */
    private LocalDate parseDateFlexibel(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            return null;
        }
        dateStr = dateStr.trim();

        // 1. ISO-Format: YYYY-MM-DD (Standard von der KI erwartet)
        try {
            return LocalDate.parse(dateStr);
        } catch (Exception ignored) {
        }

        // 2. Deutsches Format: dd.MM.yyyy (z.B. "05.03.2026")
        try {
            return LocalDate.parse(dateStr, DateTimeFormatter.ofPattern("dd.MM.yyyy"));
        } catch (Exception ignored) {
        }

        // 3. Slash-Format: dd/MM/yyyy
        try {
            return LocalDate.parse(dateStr, DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        } catch (Exception ignored) {
        }

        // 4. Kompaktes Format ohne Trennzeichen: yyyyMMdd
        try {
            if (dateStr.length() == 8 && dateStr.matches("\\d{8}")) {
                return LocalDate.parse(dateStr, DateTimeFormatter.BASIC_ISO_DATE);
            }
        } catch (Exception ignored) {
        }

        log.warn("Datum konnte mit keinem Format geparst werden: '{}'", dateStr);
        return null;
    }
}
