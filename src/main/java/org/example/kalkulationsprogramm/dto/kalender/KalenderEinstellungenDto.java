package org.example.kalkulationsprogramm.dto.kalender;

import java.util.List;

/** {@code GET/PUT /api/kalender/einstellungen} (nur Admins). */
public record KalenderEinstellungenDto(AnfrageFristDto anfrageFrist, List<KalenderSichtregelDto> sichtregeln) {
}
