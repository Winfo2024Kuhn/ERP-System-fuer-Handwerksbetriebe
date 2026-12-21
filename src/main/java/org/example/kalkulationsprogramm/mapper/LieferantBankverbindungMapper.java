package org.example.kalkulationsprogramm.mapper;

import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantBankverbindungDto;

/** Bankverbindung → DTO. */
public final class LieferantBankverbindungMapper {

    private LieferantBankverbindungMapper() {
    }

    public static LieferantBankverbindungDto toDto(LieferantBankverbindung b) {
        return new LieferantBankverbindungDto(b.getId(), b.getIban(), b.getBic(), b.getKontoinhaber(),
                b.getBankName(), b.isBestaetigt(), b.getBestaetigtAm(), b.getBestaetigtVon(),
                b.getZuletztGesehenAm(), b.getQuelle() != null ? b.getQuelle().name() : null, b.isAktiv(),
                b.isStandard(), b.getErstelltAm());
    }
}
