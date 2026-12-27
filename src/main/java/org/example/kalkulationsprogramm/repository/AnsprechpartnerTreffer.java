package org.example.kalkulationsprogramm.repository;

/**
 * Ein Ansprechpartner aus {@link LieferantAnsprechpartnerRepository#sucheKontakte} oder
 * {@link KundeAnsprechpartnerRepository#sucheKontakte}: nur, was die Empfänger-Vorschläge im E-Mail-Center
 * zeigen – bewusst ohne Telefonnummern oder Notizen.
 *
 * @param firma Name des Lieferanten bzw. Kunden
 */
public record AnsprechpartnerTreffer(Long id, String vorname, String nachname, String aufgabe, String email,
        String firma) {
}
