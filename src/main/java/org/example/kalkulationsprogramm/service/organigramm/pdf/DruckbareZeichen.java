package org.example.kalkulationsprogramm.service.organigramm.pdf;

import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.text.Normalizer;
import java.util.Map;

import org.example.kalkulationsprogramm.util.DruckTextBegrenzung;

/**
 * Die Schriften im PDF kennen nur die Zeichen von Windows-1252, alles andere ließen sie still weg. Hier wird daraus der
 * nächste lateinische Buchstabe („Łukasz“ → „Lukasz“), sonst ein Fragezeichen. Rein.
 */
final class DruckbareZeichen {

    private static final Charset ZEICHENSATZ = Charset.forName("windows-1252");
    /** Buchstaben, die sich nicht in Grundbuchstabe und Akzent zerlegen lassen. */
    private static final Map<Integer, String> OHNE_ZERLEGUNG = Map.of((int) 'Ł', "L", (int) 'ł', "l", (int) 'Đ', "D",
            (int) 'đ', "d", (int) 'ı', "i", (int) 'Ħ', "H", (int) 'ħ', "h", (int) 'ẞ', "ß");

    private DruckbareZeichen() {
    }

    /** @return nie {@code null}; leer, wenn nichts zu drucken ist */
    static String fuer(String text) {
        String einzeilig = DruckTextBegrenzung.begrenze(text, Integer.MAX_VALUE);
        if (einzeilig == null) {
            return "";
        }
        CharsetEncoder kann = ZEICHENSATZ.newEncoder();
        StringBuilder ergebnis = new StringBuilder(einzeilig.length());
        Normalizer.normalize(einzeilig, Normalizer.Form.NFC).codePoints()
                .forEach(z -> ergebnis.append(ersatz(z, kann)));
        return ergebnis.toString().strip();
    }

    private static String ersatz(int zeichen, CharsetEncoder kann) {
        String original = Character.toString(zeichen);
        if (kann.canEncode(original)) {
            return original;
        }
        String fest = OHNE_ZERLEGUNG.get(zeichen);
        if (fest != null) {
            return fest;
        }
        String grundbuchstabe = Character.toString(Normalizer.normalize(original, Normalizer.Form.NFD).codePointAt(0));
        return kann.canEncode(grundbuchstabe) ? grundbuchstabe : "?";
    }
}
