package org.example.kalkulationsprogramm.service.baustellenblatt;

/**
 * Ein erzeugtes Baustellenblatt: PDF-Bytes und ein bereinigter Dateiname (nur {@code A–Z a–z 0–9 _ -}
 * vor „.pdf“), direkt für {@code Content-Disposition} geeignet.
 */
public record BaustellenblattPdf(byte[] inhalt, String dateiname) {
}
