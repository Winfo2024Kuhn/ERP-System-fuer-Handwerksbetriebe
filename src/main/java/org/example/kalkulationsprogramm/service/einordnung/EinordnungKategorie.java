package org.example.kalkulationsprogramm.service.einordnung;

/**
 * Ablage einer Mail im E-Mail-Center. Leer (in Java {@code null}) heißt „noch nicht eingeordnet“:
 * Der Import hat die Bewertung noch nicht geschafft, {@link EinordnungNachlaeufe} versucht es erneut.
 * Als {@code VARCHAR} gespeichert, ohne Werteliste in der Datenbank.
 */
public enum EinordnungKategorie {
    POSTEINGANG,
    NEWSLETTER,
    SPAM
}
