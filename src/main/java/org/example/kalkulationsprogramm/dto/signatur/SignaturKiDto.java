package org.example.kalkulationsprogramm.dto.signatur;

import java.util.List;

/** „Mit KI gestalten“: Wunsch in eigenen Worten rein, neues eigenes HTML raus. Gespeichert wird dabei nichts. */
public final class SignaturKiDto {

    private SignaturKiDto() {
    }

    /**
     * @param verlauf frühere Runden, die älteste zuerst; höchstens zehn
     * @param bilder  Musterbilder („Mach es so wie auf dem Bild“); höchstens drei, das Frontend schickt sie jedes Mal mit
     */
    public record Anfrage(String wunsch, SignaturDaten daten, List<Runde> verlauf, List<Bild> bilder) {
    }

    /** Musterbild als {@code data:…;base64,…}. Der Name ist nur für die Oberfläche und wird nicht benutzt. */
    public record Bild(String name, String dataUri) {

        /** Weder Name noch Inhalt: Beides darf nie ins Log. */
        @Override
        public String toString() {
            return "Bild[" + (dataUri == null ? 0 : dataUri.length()) + " Zeichen]";
        }
    }

    /**
     * @param bilderMoeglich der Anbieter, über den die Funktion läuft, kann Bilder ansehen
     * @param hinweis        Satz für die Oberfläche, wenn etwas nicht geht; sonst {@code null}
     */
    public record Stand(boolean verfuegbar, boolean bilderMoeglich, String hinweis) {
    }

    public record Runde(String wunsch, String antwort) {
    }

    /** @param antwort ein bis zwei Sätze, was die KI geändert hat */
    public record Antwort(String html, String antwort, List<String> hinweise) {
    }
}
