package org.example.kalkulationsprogramm.domain;

/** Art eines Kalendereintrags (Spalte {@code kalender_eintrag.art}, VARCHAR ohne CHECK). */
public enum KalenderEintragArt {
    /** Von Hand angelegter Termin. */
    TERMIN,
    /** Automatischer Rückmelde-Termin zu einer Website-Anfrage ({@code AnfrageAntwortFristService}). */
    ANFRAGE_FRIST
}
