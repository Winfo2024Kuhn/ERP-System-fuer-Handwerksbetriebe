package org.example.kalkulationsprogramm.service.zeugnis;

import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;

/**
 * Was der Angemeldete sehen und tun darf.
 *
 * @param typen          sichtbare Belegarten; Angaben anderer Belege fehlen in den Antworten
 * @param darfBearbeiten ihm ist ein Mitarbeiter zugeordnet, unter dessen Namen gespeichert wird
 */
public record ZeugnisSicht(Set<LieferantDokumentTyp> typen, boolean darfBearbeiten) {

    boolean darf(LieferantDokumentTyp typ) {
        return typen.contains(typ);
    }
}
