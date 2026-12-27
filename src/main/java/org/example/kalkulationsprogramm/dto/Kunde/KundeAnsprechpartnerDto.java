package org.example.kalkulationsprogramm.dto.Kunde;

import org.example.kalkulationsprogramm.dto.ansprechpartner.AnsprechpartnerFelderDto;

import lombok.Getter;
import lombok.Setter;

/**
 * Ansprechpartner eines Kunden für den Reiter „Ansprechpartner“
 * ({@code GET/POST/PUT /api/kunden/{kundeId}/ansprechpartner}).
 */
@Getter
@Setter
public class KundeAnsprechpartnerDto extends AnsprechpartnerFelderDto {
    private Long id;
    /** Name und Anrede dieser Person stehen auf Dokumenten und in Mails; höchstens eine je Kunde. */
    private boolean hauptansprechpartner;
}
