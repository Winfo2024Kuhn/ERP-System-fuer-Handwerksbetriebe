package org.example.kalkulationsprogramm.service.nummern;

import org.example.kalkulationsprogramm.domain.Kunde;

/** Was die Nummernvergabe von einem Kunden braucht. */
public record NummernKunde(Long id, String kundennummer) {

    /** {@code null}, wenn kein (gespeicherter) Kunde da ist. */
    public static NummernKunde von(Kunde kunde) {
        return kunde == null || kunde.getId() == null ? null : new NummernKunde(kunde.getId(), kunde.getKundennummer());
    }
}
