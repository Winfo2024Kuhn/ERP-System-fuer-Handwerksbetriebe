package org.example.kalkulationsprogramm.dto.offeneposten;

import java.time.LocalDate;
import java.util.List;

/** Body von {@code POST /api/offene-posten/eingang/sammelueberweisung/vorschau}. */
public record SammelueberweisungVorschauAnfrage(List<Long> ids, LocalDate ausfuehrungsdatum) {
}
