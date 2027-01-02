package org.example.kalkulationsprogramm.service.kundenzahlung;

import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;

/** Was das Storno oder Verwerfen eines Kassenbelegs an der bezahlten Kundenrechnung bewirkt hat. */
public record Barstorno(Art art, Long rechnungId, String rechnungsnummer) {

    public enum Art {
        /** Die Barzahlung ist zurückgenommen, die Rechnung ist wieder offen. */
        WIEDER_OFFEN,
        /** An der Rechnung steht inzwischen eine andere Zahlung als die des Belegs; sie bleibt stehen. */
        ANDERE_ZAHLUNG,
        /** Die Rechnung war schon offen oder bleibt erledigt, weil sie storniert oder ganz gutgeschrieben ist. */
        UNVERAENDERT
    }

    static Barstorno von(Art art, ProjektGeschaeftsdokument rechnung) {
        return new Barstorno(art, rechnung.getId(), rechnung.getDokumentid());
    }

    /** Was der Nutzer danach wissen muss; {@code null} = nichts. */
    public String hinweis() {
        return art == Art.ANDERE_ZAHLUNG ? "Die Rechnung " + rechnungsnummer
                + " bleibt bezahlt, weil dort eine andere Zahlung steht. Prüf sie in den Offenen Posten." : null;
    }

    /** Satz für den Verlauf des Belegs; leer, wenn sich an der Rechnung nichts geändert hat. */
    public String verlauf() {
        return switch (art) {
            case WIEDER_OFFEN -> "Kundenrechnung ID " + rechnungId
                    + ": bezahlt von ja auf nein zurückgesetzt (Barzahlung storniert).";
            case ANDERE_ZAHLUNG -> hinweis();
            case UNVERAENDERT -> "";
        };
    }
}
