package org.example.kalkulationsprogramm.repository;

/**
 * Eine Zeile aus {@link AusgangsGeschaeftsDokumentRepository#findeErsatzBezuege}: der Entwurf
 * {@code ersatzId} ersetzt die stornierte Rechnung {@code originalId}; {@code stornoId} ist deren
 * Stornorechnung ({@code null}, falls es keine gibt).
 */
public record ErsatzBezug(Long ersatzId, String ersatzNummer, Long originalId, String originalNummer, Long stornoId) {
}
