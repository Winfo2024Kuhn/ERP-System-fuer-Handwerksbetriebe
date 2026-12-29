package org.example.kalkulationsprogramm.service.scan;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;

/**
 * Was ein Mitarbeiter am Handy scannen darf, laut Einstellungen → Abteilungen &amp; Rechte. Das Recht „Belege“ deckt
 * jede Art ab.
 *
 * @param scanbar       Arten mit dem Recht „Scannen“
 * @param betraegeSehen Recht „Sehen“ für Belege; ohne es zeigt das Handy keine Beträge
 */
public record ScanRechte(Set<LieferantDokumentTyp> scanbar, boolean betraegeSehen) {

    static ScanRechte aus(LieferantDokumentDto.BerechtigungenResponse rechte) {
        return new ScanRechte(Set.copyOf(rechte.getScanbarTypen()),
                rechte.getSichtbareTypen().contains(LieferantDokumentTyp.BELEG));
    }

    public boolean darfScannen() {
        return !scanbar.isEmpty();
    }

    /** Recht „Belege scannen“: jede Art, dazu „nur Teile für die Firma“. */
    public boolean darfAlles() {
        return scanbar.contains(LieferantDokumentTyp.BELEG);
    }

    public boolean darf(LieferantDokumentTyp typ) {
        return darfAlles() || scanbar.contains(typ);
    }

    /** Arten, die der Mitarbeiter wählen darf. */
    public List<ScanArt> arten() {
        return Arrays.stream(ScanArt.values()).filter(art -> darf(art.typ())).toList();
    }

    /** Die Art, die ohne Ergebnis der KI feststeht, weil der Mitarbeiter nur diese scannen darf; sonst {@code null}. */
    public LieferantDokumentTyp einzigeArt() {
        return !darfAlles() && scanbar.size() == 1 ? scanbar.iterator().next() : null;
    }
}
