package org.example.kalkulationsprogramm.dto.ansprechpartner;

import java.time.LocalDate;

import lombok.Getter;
import lombok.Setter;

/**
 * Die Felder eines Ansprechpartners, gleich bei Kunden und Lieferanten: Eingabe beim Anlegen und Ändern
 * und Grundlage der Antworten. In Antworten sind leere Felder {@code null}; {@code anrede} ist ein Wert von
 * {@code Anrede} oder {@code null}. Geprüft und bereinigt (trimmen, leer → {@code null}, Längen, E-Mail)
 * wird in {@code AnsprechpartnerEingabe}, damit die Meldungen als ein verständlicher Satz zurückkommen.
 */
@Getter
@Setter
public class AnsprechpartnerFelderDto {
    private String anrede;
    private String vorname;
    private String nachname;
    private String aufgabe;
    private String telefon;
    private String mobiltelefon;
    private String email;
    private String notiz;
    /** Geburtstag; erscheint im Kalender ohne Jahr und Alter. */
    private LocalDate geburtstag;
}
