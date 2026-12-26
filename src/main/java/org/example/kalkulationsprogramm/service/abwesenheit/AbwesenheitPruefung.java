package org.example.kalkulationsprogramm.service.abwesenheit;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitSpeichern;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.springframework.util.StringUtils;

/** Prüft die Angaben einer Abwesenheit, bevor sie gespeichert wird; Fehler werden zu HTTP 400 mit Klartext. */
final class AbwesenheitPruefung {

    static final int MAX_TITEL = 200;
    static final int MAX_BETREFF = 300;
    static final int MAX_NACHRICHT = 100_000;
    private static final int FRUEHESTES_JAHR = 2000;
    private static final int SPAETESTES_JAHR = 2100;

    private AbwesenheitPruefung() {
    }

    static void pruefe(AbwesenheitSpeichern eingabe, LocalDate heute) {
        if (eingabe == null || eingabe.von() == null || eingabe.bis() == null) {
            throw new UngueltigeEingabeException("Bitte gib an, von wann bis wann du abwesend bist.");
        }
        if (jahrFalsch(eingabe.von()) || jahrFalsch(eingabe.bis())) {
            throw new UngueltigeEingabeException("Das Jahr stimmt nicht. Bitte prüf die Daten.");
        }
        if (eingabe.bis().isBefore(eingabe.von())) {
            throw new UngueltigeEingabeException("Das Ende liegt vor dem Beginn. Bitte prüf die Daten.");
        }
        if (eingabe.aktiv() && eingabe.bis().isBefore(heute)) {
            throw new UngueltigeEingabeException("Dieser Zeitraum ist schon vorbei. Bitte wähl ein Ende ab heute.");
        }
        if (eingabe.betreff() != null && eingabe.betreff().strip().length() > MAX_BETREFF) {
            throw new UngueltigeEingabeException("Der Betreff ist zu lang (höchstens " + MAX_BETREFF + " Zeichen).");
        }
        // Länge vor Inhalt: Der Text wird erst danach zerlegt.
        if (eingabe.nachricht() != null && eingabe.nachricht().length() > MAX_NACHRICHT) {
            throw new UngueltigeEingabeException("Die Nachricht ist zu lang (höchstens 100.000 Zeichen).");
        }
        if (AbwesenheitText.istLeer(eingabe.nachricht())) {
            throw new UngueltigeEingabeException("Bitte schreib eine Nachricht.");
        }
    }

    /** Interner Titel; leer = {@code ersatz}. */
    static String titel(String eingabe, String ersatz) {
        if (!StringUtils.hasText(eingabe)) {
            return ersatz;
        }
        String titel = eingabe.strip();
        if (titel.length() > MAX_TITEL) {
            throw new UngueltigeEingabeException("Der Titel ist zu lang (höchstens " + MAX_TITEL + " Zeichen).");
        }
        return titel;
    }

    private static boolean jahrFalsch(LocalDate tag) {
        return tag.getYear() < FRUEHESTES_JAHR || tag.getYear() > SPAETESTES_JAHR;
    }
}
