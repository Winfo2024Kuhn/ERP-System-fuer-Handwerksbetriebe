package org.example.kalkulationsprogramm.repository;

/**
 * Ein Treffer aus {@link LieferantAnsprechpartnerRepository#sucheKontakte}: nur, was die
 * Empfänger-Vorschläge im E-Mail-Center zeigen (Person, Aufgabe, Adresse, Lieferantenname) –
 * bewusst ohne Telefonnummern oder Notizen.
 */
public record LieferantKontaktTreffer(Long id, String vorname, String nachname, String aufgabe, String email,
        String lieferantenname) {
}
