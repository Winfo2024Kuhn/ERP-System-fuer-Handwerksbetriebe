package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegPosition;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegPositionRepository;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.util.MwstSatz;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Beleg-Liste für den Steuerberater (#58): geprüfte Bar-Belege im Zeitraum, eine Zeile pro Beleg. Bei
 * {@code TEILWEISE} stehen dort nur die Firmen-Anteile, dazu die Original-Bruttosumme und ein Kurztext der
 * gewählten Positionen, damit der Steuerberater den Beleg dem Original zuordnen kann. Bank, Kreditkarte und sonstige
 * Belege kommen über eigene Wege zum Steuerberater und fehlen hier.
 */
@Service
@RequiredArgsConstructor
public class BelegSteuerberaterExport {

    private static final int MAX_POSITIONEN_IM_HINWEIS = 3;

    private final BelegRepository belegRepository;
    private final BelegPositionRepository belegPositionRepository;

    @Transactional(readOnly = true)
    public List<BelegDto.SteuerberaterExportEntry> eintraege(LocalDate von, LocalDate bis) {
        List<Beleg> belege = belegRepository.findValidierteImZeitraumFuerExport(von, bis).stream()
                .filter(b -> b.getBelegKategorie() != null && b.getBelegKategorie().istKassenBewegung())
                .toList();
        List<BelegDto.SteuerberaterExportEntry> result = new ArrayList<>(belege.size());
        for (Beleg b : belege) {
            result.add(eintrag(b));
        }
        return result;
    }

    private BelegDto.SteuerberaterExportEntry eintrag(Beleg b) {
        boolean teilweise = b.getAufteilungsModus() == BelegAufteilungsModus.TEILWEISE
                && b.getBetragFirmaBrutto() != null;

        BigDecimal netto = teilweise ? b.getBetragFirmaNetto() : b.getBetragNetto();
        BigDecimal brutto = teilweise ? b.getBetragFirmaBrutto() : b.getBetragBrutto();
        BigDecimal mwst = teilweise ? b.getBetragFirmaMwst() : BelegKassenbuch.differenzMwst(b);

        Integer positionenGesamt = null;
        Integer positionenFirma = null;
        String positionenHinweis = null;
        if (teilweise) {
            List<BelegPosition> positionen = belegPositionRepository.findByBelegIdOrderBySortierungAsc(b.getId());
            positionenGesamt = positionen.size();
            List<BelegPosition> firma = positionen.stream().filter(BelegPosition::isIstFuerFirma).toList();
            positionenFirma = firma.size();
            positionenHinweis = positionenHinweis(firma);
        }

        return BelegDto.SteuerberaterExportEntry.builder()
                .belegId(b.getId())
                .belegDatum(b.getBelegDatum())
                .belegNummer(b.getBelegNummer())
                .lieferantName(b.getLieferant() != null ? b.getLieferant().getLieferantenname() : null)
                .belegKategorie(b.getBelegKategorie() != null ? b.getBelegKategorie().name() : null)
                .dokumentTyp(b.getDokumentTyp() != null ? b.getDokumentTyp().name() : null)
                .sachkontoNummer(b.getSachkonto() != null ? b.getSachkonto().getNummer() : null)
                .sachkontoBezeichnung(b.getSachkonto() != null ? b.getSachkonto().getBezeichnung() : null)
                .betragNetto(netto)
                .betragBrutto(brutto)
                .betragMwst(mwst)
                .mwstSatz(MwstSatz.alsProzent(b.getMwstSatz()))
                .notiz(b.getNotiz())
                .beschreibung(b.getBeschreibung())
                .aufteilungsModus(b.getAufteilungsModus() != null ? b.getAufteilungsModus().name() : null)
                .gesamtBruttoOriginal(teilweise ? b.getBetragBrutto() : null)
                .anzahlPositionenGesamt(positionenGesamt)
                .anzahlPositionenFirma(positionenFirma)
                .positionenHinweis(positionenHinweis)
                .build();
    }

    /** Die ersten drei Firmen-Positionen, bei mehr mit „(+N weitere)“. */
    private static String positionenHinweis(List<BelegPosition> firmaPositionen) {
        if (firmaPositionen == null || firmaPositionen.isEmpty()) return null;
        int limit = Math.min(MAX_POSITIONEN_IM_HINWEIS, firmaPositionen.size());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < limit; i++) {
            BelegPosition p = firmaPositionen.get(i);
            String txt = p.getBeschreibung() != null && !p.getBeschreibung().isBlank()
                    ? p.getBeschreibung().trim()
                    : ("Pos " + p.getSortierung());
            if (i > 0) sb.append(" · ");
            sb.append(txt);
        }
        int weitere = firmaPositionen.size() - limit;
        if (weitere > 0) sb.append(" (+").append(weitere).append(" weitere)");
        return sb.toString();
    }
}
