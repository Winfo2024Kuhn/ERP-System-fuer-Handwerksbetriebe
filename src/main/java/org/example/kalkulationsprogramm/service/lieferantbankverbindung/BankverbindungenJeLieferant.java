package org.example.kalkulationsprogramm.service.lieferantbankverbindung;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantBankverbindungRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Lädt die aktiven Bankverbindungen aller Lieferanten einer Rechnungsliste mit einer Abfrage
 * (Offene Posten, Sammelüberweisung) – keine Abfrage je Rechnung.
 */
@Component
@RequiredArgsConstructor
public class BankverbindungenJeLieferant {

    private final LieferantBankverbindungRepository repository;

    /** Lieferanten-ID → aktive Verbindungen; Lieferanten ohne Verbindung fehlen in der Map. */
    public Map<Long, List<LieferantBankverbindung>> fuer(Collection<LieferantGeschaeftsdokument> rechnungen) {
        List<Long> lieferantIds = rechnungen.stream().map(BankverbindungenJeLieferant::lieferantId)
                .filter(Objects::nonNull).distinct().toList();
        if (lieferantIds.isEmpty()) {
            return Map.of();
        }
        return repository.findAktiveFuerLieferanten(lieferantIds).stream()
                .collect(Collectors.groupingBy(b -> b.getLieferant().getId()));
    }

    /** Die aktiven Verbindungen zum Lieferanten der Rechnung aus {@link #fuer}; leer ohne Lieferant. */
    public static List<LieferantBankverbindung> aktiveFuer(Map<Long, List<LieferantBankverbindung>> jeLieferant,
            LieferantGeschaeftsdokument gd) {
        Long id = lieferantId(gd);
        return id == null ? List.of() : jeLieferant.getOrDefault(id, List.of());
    }

    /** Lieferanten-ID einer Rechnung oder {@code null}. */
    public static Long lieferantId(LieferantGeschaeftsdokument gd) {
        if (gd.getDokument() == null || gd.getDokument().getLieferant() == null) {
            return null;
        }
        return gd.getDokument().getLieferant().getId();
    }
}
