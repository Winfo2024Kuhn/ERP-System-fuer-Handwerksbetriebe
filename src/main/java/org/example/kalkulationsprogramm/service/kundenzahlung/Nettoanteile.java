package org.example.kalkulationsprogramm.service.kundenzahlung;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.service.steuer.SteuerartErmittlung;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Ermittelt den Nettoanteil einer Kundenrechnung: aus dem eigenen Ausgangsdokument, sonst (hochgeladene oder von Hand
 * erfasste Rechnung ohne Nettobetrag) aus der Umsatzsteuer der Firmeneinstellung.
 */
@Component
@RequiredArgsConstructor
public class Nettoanteile {

    private final AusgangsGeschaeftsDokumentRepository dokumente;
    private final SteuerartErmittlung steuerart;

    public Nettoanteil fuer(ProjektGeschaeftsdokument posten) {
        return dokumente.findByDokumentNummer(posten.getDokumentid())
                .filter(Nettoanteile::hatBetraege)
                .map(d -> new Nettoanteil(d.getBetragNetto(), d.getBetragBrutto()))
                .orElseGet(() -> new Nettoanteil(BigDecimal.ONE, BigDecimal.ONE.add(steuerart.aktuell().getSatz())));
    }

    private static boolean hatBetraege(AusgangsGeschaeftsDokument dokument) {
        return dokument.getBetragNetto() != null && dokument.getBetragBrutto() != null
                && dokument.getBetragBrutto().signum() != 0;
    }
}
