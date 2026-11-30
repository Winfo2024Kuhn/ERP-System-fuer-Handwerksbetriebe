package org.example.kalkulationsprogramm.dto;

/** Jahr, Monat ({@code null} = Jahreswerte) und Dokumentart einer BWA von Hand ändern. */
public record BwaAendernRequest(Integer jahr, Integer monat, String dokumentArt) {
}
