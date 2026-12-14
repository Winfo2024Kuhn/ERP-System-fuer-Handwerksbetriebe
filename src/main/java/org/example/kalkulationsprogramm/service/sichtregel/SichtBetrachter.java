package org.example.kalkulationsprogramm.service.sichtregel;

import java.util.Set;

/**
 * Wer gerade schaut – ermittelt nur über {@link SichtBetrachterErmittlung}, nie aus Request-Werten.
 *
 * @param siehtAlles     Admin (PC) oder Geschäftsführung (PC und Handy): sieht jeden Bereich
 * @param mitarbeiterId  eigener aktiver Mitarbeiter, sonst {@code null} („man selbst“ greift dann nie)
 * @param abteilungIds   Abteilungen dieses Mitarbeiters
 */
public record SichtBetrachter(boolean siehtAlles, Long mitarbeiterId, Set<Long> abteilungIds) {

    /** Ohne Anmeldung oder ohne aktiven Mitarbeiter: sieht nur Bereiche, die für alle gelten. */
    public static final SichtBetrachter NIEMAND = new SichtBetrachter(false, null, Set.of());

    public SichtBetrachter {
        abteilungIds = abteilungIds == null ? Set.of() : Set.copyOf(abteilungIds);
    }
}
