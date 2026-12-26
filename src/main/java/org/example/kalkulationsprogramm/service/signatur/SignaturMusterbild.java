package org.example.kalkulationsprogramm.service.signatur;

import java.util.Base64;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.dto.signatur.SignaturKiDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.ki.KiTeil;

/**
 * Prüft die Musterbilder, die der Admin der KI zeigt. Der Typ kommt aus den ersten Bytes, nicht aus der Angabe des
 * Browsers. Die Bilder werden weder gespeichert noch protokolliert.
 */
final class SignaturMusterbild {

    static final int MAX_ANZAHL = 3;
    static final int MAX_BYTES = 5 * 1024 * 1024;
    /** Darüber lehnen die KI-Anbieter die ganze Anfrage ab (Grenze wie bei {@code LohnKiAuslesen}). */
    static final int MAX_BYTES_GESAMT = 14 * 1024 * 1024;

    private static final String BASE64 = ";base64,";

    private SignaturMusterbild() {
    }

    static List<KiTeil.Datei> lies(List<SignaturKiDto.Bild> bilder) {
        if (bilder == null || bilder.isEmpty()) {
            return List.of();
        }
        if (bilder.size() > MAX_ANZAHL) {
            throw new UngueltigeEingabeException("Es gehen höchstens 3 Bilder auf einmal.");
        }
        List<KiTeil.Datei> dateien = bilder.stream().map(SignaturMusterbild::lies).toList();
        if (dateien.stream().mapToLong(d -> d.daten().length).sum() > MAX_BYTES_GESAMT) {
            throw new UngueltigeEingabeException("Die Bilder sind zusammen zu groß (höchstens 14 MB). Bitte nimm kleinere oder weniger Bilder.");
        }
        return dateien;
    }

    private static KiTeil.Datei lies(SignaturKiDto.Bild bild) {
        String uri = bild == null || bild.dataUri() == null ? "" : bild.dataUri().strip();
        int komma = uri.indexOf(BASE64);
        if (!uri.startsWith("data:") || komma < 0 || komma > 100) {
            throw falscherTyp();
        }
        int anfang = komma + BASE64.length();
        if ((uri.length() - anfang) / 4 * 3L - 2 > MAX_BYTES) {
            throw zuGross();
        }
        byte[] daten;
        try {
            daten = Base64.getDecoder().decode(uri.substring(anfang));
        } catch (IllegalArgumentException e) {
            throw falscherTyp();
        }
        if (daten.length > MAX_BYTES) {
            throw zuGross();
        }
        return new KiTeil.Datei(daten, typAmInhalt(daten).orElseThrow(SignaturMusterbild::falscherTyp));
    }

    private static Optional<String> typAmInhalt(byte[] d) {
        if (beginnt(d, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return Optional.of("image/png");
        }
        if (beginnt(d, 0, 0xFF, 0xD8, 0xFF)) {
            return Optional.of("image/jpeg");
        }
        return beginnt(d, 0, 'R', 'I', 'F', 'F') && beginnt(d, 8, 'W', 'E', 'B', 'P') ? Optional.of("image/webp") : Optional.empty();
    }

    private static boolean beginnt(byte[] daten, int ab, int... erwartet) {
        if (daten.length < ab + erwartet.length) {
            return false;
        }
        for (int i = 0; i < erwartet.length; i++) {
            if ((daten[ab + i] & 0xFF) != erwartet[i]) {
                return false;
            }
        }
        return true;
    }

    private static UngueltigeEingabeException falscherTyp() {
        return new UngueltigeEingabeException("Als Musterbild gehen nur PNG, JPG und WebP.");
    }

    private static UngueltigeEingabeException zuGross() {
        return new UngueltigeEingabeException("Ein Bild ist zu groß (höchstens 5 MB).");
    }
}
