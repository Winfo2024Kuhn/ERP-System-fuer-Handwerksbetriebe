package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.Comparator;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.dto.WareneingangDto;

/** Macht aus einer gespeicherten Kontrolle die Antwort für das Handy; bei Wiederholung kommt dieselbe heraus. */
final class KontrolleAntwort {

    private KontrolleAntwort() {
    }

    static WareneingangDto.Kontrolle kontrolle(WareneingangKontrolle k) {
        Mitarbeiter von = k.getMitarbeiter();
        return new WareneingangDto.Kontrolle(k.getId(), k.getKontrolliertAm(), von.getVorname() + " " + von.getNachname(),
                k.getErgebnis(), k.getReklamation() == null ? null : k.getReklamation().getId());
    }

    static WareneingangDto.KontrolleErgebnis ergebnis(WareneingangKontrolle k) {
        return new WareneingangDto.KontrolleErgebnis(kontrolle(k), k.getPositionen().stream()
                .filter(p -> p.getEingabeIndex() != null)
                .map(p -> new WareneingangDto.PositionId(p.getEingabeIndex(), p.getId()))
                .sorted(Comparator.comparingInt(WareneingangDto.PositionId::eingabeIndex)).toList());
    }
}
