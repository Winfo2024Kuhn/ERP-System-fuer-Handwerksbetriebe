package org.example.kalkulationsprogramm.dto.Lieferant;

import java.time.LocalDateTime;

/**
 * Bild eines Lieferanten (Reklamationsfoto) für Liste, Upload-Antwort und Reklamation.
 * Gebaut nur über {@link org.example.kalkulationsprogramm.mapper.LieferantBildMapper}.
 */
public class LieferantBildDto {
    public Long id;
    public String originalDateiname;
    public String url;
    /** Verkleinerte Vorschau (max. 300 px) – für Galerien und Listen, lädt deutlich schneller. */
    public String vorschauUrl;
    public String beschreibung;
    public LocalDateTime erstelltAm;
    public String mitarbeiterVorname;
    public String mitarbeiterNachname;
}
