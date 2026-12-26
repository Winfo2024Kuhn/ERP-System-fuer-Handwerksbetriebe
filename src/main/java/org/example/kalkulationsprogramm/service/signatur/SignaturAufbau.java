package org.example.kalkulationsprogramm.service.signatur;

import java.util.Arrays;
import java.util.List;

/** Aufbau einer E-Mail-Signatur: fünf fertige und das eigene HTML des Admins. */
public enum SignaturAufbau {
    KLASSISCH_FOTO("klassisch-foto", true),
    MODERN_BALKEN("modern-balken", true),
    KOMPAKT("kompakt", false),
    BANNER("banner", false),
    SCHLICHT("schlicht", false),
    /** Der Admin liefert das HTML mit Platzhaltern selbst ({@link EigenesHtmlEinsetzer}). */
    EIGENES_HTML("eigenes-html", false);

    private final String id;
    private final boolean zeigtFoto;

    SignaturAufbau(String id, boolean zeigtFoto) {
        this.id = id;
        this.zeigtFoto = zeigtFoto;
    }

    /** Kennung in der Schnittstelle und in den gespeicherten Daten. */
    public String id() {
        return id;
    }

    /** Zeigt der Aufbau ein Foto? Beim eigenen HTML entscheidet, ob {@code {{FOTO}}} vorkommt. */
    public boolean zeigtFoto(String eigenesHtml) {
        return this == EIGENES_HTML ? eigenesHtml.contains(SignaturPlatzhalter.FOTO.marke()) : zeigtFoto;
    }

    /** Unbekannte Kennungen ergeben den Grundaufbau. */
    public static SignaturAufbau ausId(String id) {
        return Arrays.stream(values()).filter(a -> a.id.equals(id)).findFirst().orElse(KLASSISCH_FOTO);
    }

    /** Die fertigen Aufbauten ohne das eigene HTML. */
    public static List<SignaturAufbau> fertige() {
        return Arrays.stream(values()).filter(a -> a != EIGENES_HTML).toList();
    }
}
