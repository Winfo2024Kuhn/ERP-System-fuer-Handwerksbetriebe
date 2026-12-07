package org.example.kalkulationsprogramm.util;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Baut aus den Anfrage-Parametern {@code seite} (ab 0) und {@code groesse} eine
 * {@link Pageable} mit serverseitiger Obergrenze – egal, was der Client schickt.
 * Gegenstück zur Antwort {@link org.example.kalkulationsprogramm.dto.Seite}.
 * Rein, ohne Spring-Bean.
 */
public final class SeitenAnfrage {

    /** Standard-Höchstwert für Einträge je Seite. */
    public static final int MAX_GROESSE = 100;

    private SeitenAnfrage() {
    }

    /**
     * @param seite       gewünschte Seite, negative Werte werden 0; so hohe Seiten, dass der Versatz
     *                    über {@code Integer.MAX_VALUE} läge, werden auf die höchste mögliche (leere) Seite gesetzt
     * @param groesse     gewünschte Einträge je Seite, begrenzt auf 1 … {@code maxGroesse}
     * @param maxGroesse  Höchstwert für diese Liste (meist {@link #MAX_GROESSE})
     * @param sortierung  stabile Sortierung (z. B. {@code datum desc, id desc}); {@code null} = unsortiert,
     *                    wenn die Abfrage selbst sortiert
     */
    public static Pageable von(int seite, int groesse, int maxGroesse, Sort sortierung) {
        int begrenzteGroesse = Math.clamp(groesse, 1, maxGroesse);
        // Hibernate rechnet den Versatz (seite * groesse) als int; darüber gäbe es einen Serverfehler.
        int hoechsteSeite = Integer.MAX_VALUE / begrenzteGroesse;
        return PageRequest.of(Math.clamp(seite, 0, hoechsteSeite), begrenzteGroesse,
                sortierung == null ? Sort.unsorted() : sortierung);
    }
}
