package org.example.kalkulationsprogramm.service.rechnungpdf;

/**
 * Welcher Layout-Block ein Wasserzeichen („ENTWURF“, „VORSCHAU“) ist: Kennung oder Typ {@code watermark}.
 * Eine Regel für das Drucken ({@code RechnungPdfService}) und die Sperre der E-Rechnung
 * ({@code ERechnungErlaubnis}), damit kein gedruckter Entwurf einen Rechnungsdatensatz bekommt.
 */
public final class Wasserzeichen {

    private static final String KENNZEICHEN = "watermark";

    private Wasserzeichen() {
    }

    public static boolean ist(String blockId, String blockTyp) {
        return KENNZEICHEN.equals(blockId) || KENNZEICHEN.equals(blockTyp);
    }
}
