package org.example.kalkulationsprogramm.service.kostenstellen;

import java.util.Locale;

import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstellenBuchungDto;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Zeile;

/** Macht aus einer Zeile der Abfrage den Eintrag der Buchungsliste (Datei-Adresse, Dateityp, Streckung). */
final class KostenstellenBuchungAbbildung {

    private static final String QUELLE_DOKUMENT = "LIEFERANT_DOKUMENT";

    private KostenstellenBuchungAbbildung() {
    }

    static KostenstellenBuchungDto zuDto(Zeile z) {
        boolean verteilt = z.streckungJahre() > 1;
        return new KostenstellenBuchungDto(z.quelle() + "-" + z.id(), z.quelle(), z.datum(), z.lieferantId(),
                z.lieferantName(), z.nummer(), z.beschreibung(), z.betrag(), z.betragImZeitraum(),
                z.prozent() == null ? null : z.prozent().doubleValue(),
                verteilt ? z.streckungJahre() : null, verteilt ? z.streckungStartJahr() : null,
                z.dokumentTyp(), z.dokumentId(), z.belegId(), dateiUrl(z), z.dateiName(),
                mimeTyp(z.mimeType(), z.dateiName()));
    }

    /** Dieselben Adressen, über die Lieferanten-Dokumente und Belege überall im Programm geöffnet werden. */
    private static String dateiUrl(Zeile z) {
        if (!z.hatDatei()) {
            return null;
        }
        if (QUELLE_DOKUMENT.equals(z.quelle())) {
            return "/api/lieferant-dokumente/" + z.dokumentId() + "/download";
        }
        return "/api/buchhaltung/belege/" + z.belegId() + "/datei";
    }

    /** Gespeicherter Typ ohne Zusätze wie „; charset=binary“, sonst aus der Dateiendung. */
    private static String mimeTyp(String gespeichert, String dateiName) {
        if (gespeichert != null && !gespeichert.isBlank()) {
            int semikolon = gespeichert.indexOf(';');
            String typ = (semikolon < 0 ? gespeichert : gespeichert.substring(0, semikolon)).trim();
            if (!typ.isEmpty()) {
                return typ.toLowerCase(Locale.ROOT);
            }
        }
        if (dateiName == null) {
            return null;
        }
        int punkt = dateiName.lastIndexOf('.');
        if (punkt < 0) {
            return null;
        }
        return switch (dateiName.substring(punkt + 1).toLowerCase(Locale.ROOT)) {
            case "pdf" -> "application/pdf";
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "webp" -> "image/webp";
            case "heic" -> "image/heic";
            case "heif" -> "image/heif";
            default -> null;
        };
    }
}
