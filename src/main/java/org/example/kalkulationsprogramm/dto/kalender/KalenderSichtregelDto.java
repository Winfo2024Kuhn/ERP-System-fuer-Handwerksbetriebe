package org.example.kalkulationsprogramm.dto.kalender;

import java.util.List;

/**
 * „Wer sieht was“ für eine Art von Kalendereinträgen.
 *
 * @param art            {@code URLAUB | KRANKHEIT | FORTBILDUNG_ZEITAUSGLEICH | GEBURTSTAG_MITARBEITER | GEBURTSTAG_KONTAKTE}
 * @param nurAbteilungen {@code false} = alle sehen es; {@code true} = nur die Abteilungen in {@code abteilungIds}
 * @param abteilungIds   bei {@code nurAbteilungen = false} immer leer
 */
public record KalenderSichtregelDto(String art, Boolean nurAbteilungen, List<Long> abteilungIds) {
}
