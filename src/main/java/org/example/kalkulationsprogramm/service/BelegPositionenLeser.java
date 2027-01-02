package org.example.kalkulationsprogramm.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.BelegPosition;
import org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentKiAufruf;
import org.example.kalkulationsprogramm.util.MwstSatz;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Liest die einzelnen Posten eines Kassenbons per KI, damit der Mitarbeiter anhaken kann, was für die Firma ist. Alle
 * Positionen starten mit {@code istFuerFirma=false}. Speichert nichts und braucht keine Transaktion.
 */
@Component
@RequiredArgsConstructor
public class BelegPositionenLeser {

    /** Bewusst kurz: je Position nur, was die Liste zum Anhaken braucht. */
    private static final String PROMPT = """
            Extrahiere ALLE einzelnen Posten/Zeilen dieses Belegs als JSON.
            Antworte AUSSCHLIESSLICH mit gueltigem JSON (keine Erklaerungen, kein Markdown).

            Format:
            {
              "positionen": [
                {
                  "beschreibung": "Artikelname wie auf dem Bon",
                  "menge": 1.0,
                  "einheit": "St" | "kg" | "l" | null,
                  "einzelpreis": 4.99,
                  "betragBrutto": 4.99,
                  "mwstSatz": 19.00
                }
              ]
            }

            Regeln:
            - JEDE Zeile, die einen Preis hat, ist eine Position (auch Pfand, Rabatt).
            - Rabatte als negativen Betrag.
            - mwstSatz aus dem Bon ablesen (oft als A=19%, B=7% gekennzeichnet).
              Wenn nicht erkennbar: Lebensmittel/Grundnahrung -> 7, sonst -> 19.
            - betragBrutto = was tatsaechlich fuer diese Zeile gezahlt wird.
            - Wenn der Bon nur eine Gesamtsumme ohne Einzelposten hat: leeres Array.
            - Beschreibung kurz halten (max 80 Zeichen), Original-Schreibweise behalten.
            """;

    private static final int MAX_BESCHREIBUNG = 500;

    private final DokumentKiAufruf kiAufruf;
    private final ObjectMapper objectMapper;

    /**
     * @param mimeType {@code null} = PDF
     * @return die Posten, leer bei einem Bon ohne Einzelposten; {@code Optional.empty()}, wenn die KI abgeschaltet ist
     *         oder nichts geliefert hat
     * @throws IOException      Datei nicht lesbar
     * @throws RuntimeException Fehler der KI oder unlesbare Antwort
     */
    public Optional<List<BelegPosition>> lies(Path datei, String mimeType) throws IOException {
        String json = kiAufruf.rufKiMitPrompt(Files.readAllBytes(datei),
                mimeType != null ? mimeType : "application/pdf", PROMPT);
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        List<BelegPosition> ergebnis = new ArrayList<>();
        for (JsonNode n : objectMapper.readTree(json).path("positionen")) {
            ergebnis.add(position(n, ergebnis.size()));
        }
        return Optional.of(ergebnis);
    }

    private static BelegPosition position(JsonNode n, int sortierung) {
        BelegPosition p = new BelegPosition();
        p.setSortierung(sortierung);
        p.setBeschreibung(textOderErsatz(n.path("beschreibung"), "Position " + (sortierung + 1)));
        p.setMenge(zahl(n.path("menge")));
        p.setEinheit(text(n.path("einheit")));
        p.setEinzelpreis(zahl(n.path("einzelpreis")));
        p.setBetragBrutto(zahl(n.path("betragBrutto")));
        p.setMwstSatz(MwstSatz.alsProzent(zahl(n.path("mwstSatz"))));
        p.setIstFuerFirma(false);
        return p;
    }

    private static String text(JsonNode n) {
        String wert = n.asString(null);
        return wert == null || wert.isBlank() ? null : wert.trim();
    }

    private static String textOderErsatz(JsonNode n, String ersatz) {
        String wert = text(n);
        if (wert == null) {
            return ersatz;
        }
        return wert.length() > MAX_BESCHREIBUNG ? wert.substring(0, MAX_BESCHREIBUNG) : wert;
    }

    private static BigDecimal zahl(JsonNode n) {
        String wert = n.asString("").trim().replace(',', '.');
        try {
            return wert.isEmpty() ? null : new BigDecimal(wert);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
