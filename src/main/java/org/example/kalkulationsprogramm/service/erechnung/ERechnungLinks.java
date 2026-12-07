package org.example.kalkulationsprogramm.service.erechnung;

import java.util.Locale;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.service.LieferantDateiablage;

/**
 * Adresse und Dateiname für den Download der Original-XML eines Lieferanten-Belegs
 * ({@code GET /api/lieferanten/{lieferantId}/dokumente/{dokumentId}/original-xml}). Alle
 * Antworten, die einen Beleg beschreiben, bauen {@code originalXmlUrl} hierüber.
 */
public final class ERechnungLinks {

    private static final String ERSATZNAME = "e-rechnung.xml";

    /** Vorsatz {@code <UUID>_}, mit dem Mail-Import und Upload ihre Dateien speichern. */
    private static final Pattern UUID_VORSATZ = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}_");

    private ERechnungLinks() {
    }

    /** Adresse des XML-Downloads – {@code null}, wenn zum Beleg keine Original-XML vermerkt ist. */
    public static String originalXmlUrl(LieferantDokument dokument) {
        if (dokument == null || dokument.getId() == null || dokument.getLieferant() == null
                || dokument.getOriginalXmlDateiname() == null || dokument.getOriginalXmlDateiname().isBlank()) {
            return null;
        }
        return "/api/lieferanten/" + dokument.getLieferant().getId() + "/dokumente/" + dokument.getId()
                + "/original-xml";
    }

    /**
     * Name, unter dem der Browser die XML speichert: der ursprüngliche Dateiname ohne den
     * UUID-Vorsatz der Ablage, bereinigt wie ein Upload-Name und immer mit der Endung {@code .xml}.
     */
    public static String originalXmlDateiname(LieferantDokument dokument) {
        String gespeichert = dokument == null ? null : dokument.getOriginalXmlDateiname();
        if (gespeichert == null) {
            return ERSATZNAME;
        }
        String name = LieferantDateiablage.bereinigterDateiname(
                UUID_VORSATZ.matcher(gespeichert).replaceFirst(""), null);
        if (name == null) {
            return ERSATZNAME;
        }
        return name.toLowerCase(Locale.ROOT).endsWith(".xml") ? name : name + ".xml";
    }
}
