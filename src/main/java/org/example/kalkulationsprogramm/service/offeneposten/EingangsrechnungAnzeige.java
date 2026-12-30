package org.example.kalkulationsprogramm.service.offeneposten;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.offeneposten.EingangsrechnungDto;
import org.example.kalkulationsprogramm.dto.offeneposten.ZurueckgestelltDto;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungLinks;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungenJeLieferant;
import org.example.kalkulationsprogramm.service.wareneingang.RechnungsRueckstellung;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Baut die {@link EingangsrechnungDto}s der Offenen Posten. Die Bankverbindungen aller Lieferanten
 * einer Liste kommen mit einer Abfrage ({@link BankverbindungenJeLieferant}), ebenso gesammelt, was wegen fehlender
 * oder beanstandeter Ware zurückgestellt ist ({@link RechnungsRueckstellung}); daraus entstehen
 * {@code ueberweisungSperrgrund} ({@link UeberweisungsPruefung}) und der Hinweis „Neue Bankverbindung“.
 * Muss in einer offenen Sitzung laufen, wenn Dokument oder Lieferant der Rechnungen noch nicht geladen sind.
 */
@Component
@RequiredArgsConstructor
public class EingangsrechnungAnzeige {

    private final BankverbindungenJeLieferant bankverbindungen;
    private final RechnungsRueckstellung rueckstellung;
    private final Clock clock;

    public List<EingangsrechnungDto> liste(List<LieferantGeschaeftsdokument> rechnungen, boolean darfGenehmigen) {
        Map<Long, List<LieferantBankverbindung>> jeLieferant = bankverbindungen.fuer(rechnungen);
        Map<Long, ZurueckgestelltDto> zurueckgestellt = rueckstellung.fuer(rechnungen);
        LocalDate heute = LocalDate.now(clock);
        return rechnungen.stream().map(gd -> dto(gd, darfGenehmigen,
                BankverbindungenJeLieferant.aktiveFuer(jeLieferant, gd), zurueckgestellt.get(gd.getId()), heute))
                .toList();
    }

    public EingangsrechnungDto eine(LieferantGeschaeftsdokument gd, boolean darfGenehmigen) {
        return liste(List.of(gd), darfGenehmigen).get(0);
    }

    private static EingangsrechnungDto dto(LieferantGeschaeftsdokument gd, boolean darfGenehmigen,
            List<LieferantBankverbindung> aktive, ZurueckgestelltDto zurueckgestellt, LocalDate heute) {
        EingangsrechnungDto dto = new EingangsrechnungDto();
        dto.id = gd.getId();
        dto.dokumentNummer = gd.getDokumentNummer();
        dto.dokumentDatum = gd.getDokumentDatum();
        dto.zahlungsziel = gd.getZahlungsziel();
        dto.betragNetto = gd.getBetragNetto() != null ? gd.getBetragNetto().doubleValue() : null;
        dto.betragBrutto = gd.getBetragBrutto() != null ? gd.getBetragBrutto().doubleValue() : null;
        dto.bezahlt = Boolean.TRUE.equals(gd.getBezahlt());
        dto.bezahltAm = gd.getBezahltAm();
        dto.bereitsGezahlt = Boolean.TRUE.equals(gd.getBereitsGezahlt());
        dto.zahlungsart = gd.getZahlungsart();
        dto.genehmigt = Boolean.TRUE.equals(gd.getGenehmigt());
        dto.darfGenehmigen = darfGenehmigen;
        dto.referenzNummer = gd.getReferenzNummer();
        zahlung(dto, gd, heute);
        dokument(dto, gd.getDokument());
        if (dto.zahlungsziel != null && !dto.bezahlt) {
            dto.ueberfaellig = heute.isAfter(dto.zahlungsziel);
        }
        dto.zurueckgestellt = zurueckgestellt;
        dto.ueberweisungSperrgrund = UeberweisungsPruefung.pruefe(gd, aktive, zurueckgestellt != null).sperrgrund();
        dto.fehlendeAngaben = EingangsrechnungPruefhinweise.fuer(gd, bankverbindungHinweis(gd, aktive));
        return dto;
    }

    private static void zahlung(EingangsrechnungDto dto, LieferantGeschaeftsdokument gd, LocalDate heute) {
        dto.skontoTage = gd.getSkontoTage();
        dto.skontoProzent = gd.getSkontoProzent() != null ? gd.getSkontoProzent().doubleValue() : null;
        dto.nettoTage = gd.getNettoTage();
        dto.tatsaechlichGezahlt = gd.getTatsaechlichGezahlt() != null ? gd.getTatsaechlichGezahlt().doubleValue()
                : null;
        dto.mitSkonto = Boolean.TRUE.equals(gd.getMitSkonto());
        dto.gezahltBestaetigen = Boolean.TRUE.equals(gd.getGezahltBestaetigen());
        var vorschlag = gd.vorschlagGezahlt(heute);
        dto.vorschlagGezahltBrutto = vorschlag != null ? vorschlag.doubleValue() : null;
        var mitSkonto = gd.betragMitSkonto();
        dto.betragMitSkonto = mitSkonto != null ? mitSkonto.doubleValue() : null;
        if (gd.getSkontoTage() != null && gd.getDokumentDatum() != null && !dto.bezahlt) {
            dto.skontoFrist = gd.skontoFrist();
            long verbleibend = ChronoUnit.DAYS.between(heute, dto.skontoFrist);
            dto.skontoVerbleibendeTage = (int) verbleibend;
            dto.skontoAbgelaufen = verbleibend < 0;
        }
    }

    private static void dokument(EingangsrechnungDto dto, LieferantDokument dokument) {
        if (dokument == null) {
            return;
        }
        dto.dokumentId = dokument.getId();
        dto.dateiname = dokument.getEffektiverDateiname();
        dto.originalXmlUrl = ERechnungLinks.originalXmlUrl(dokument);
        dto.lesefassung = dokument.isLesefassung();
        dto.typ = dokument.getTyp() != null ? dokument.getTyp().name() : null;
        if (dokument.getLieferant() != null) {
            dto.lieferantId = dokument.getLieferant().getId();
            dto.lieferantName = dokument.getLieferant().getLieferantenname();
        }
        if (dokument.getAttachment() != null) {
            // Dokument aus E-Mail-Anhang – Download über die E-Mail-API
            var anhang = dokument.getAttachment();
            if (anhang.getEmail() != null) {
                dto.pdfUrl = "/api/emails/" + anhang.getEmail().getId() + "/attachments/" + anhang.getId();
            }
        } else if (dokument.getGespeicherterDateiname() != null) {
            dto.pdfUrl = "/api/lieferanten/" + dto.lieferantId + "/dokumente/" + dokument.getId() + "/download";
        }
    }

    private static EingangsrechnungPruefhinweise.Bankverbindung bankverbindungHinweis(LieferantGeschaeftsdokument gd,
            List<LieferantBankverbindung> aktive) {
        if (gd.getBankverbindung() == null) {
            return EingangsrechnungPruefhinweise.Bankverbindung.OK;
        }
        LieferantBankverbindung aufRechnung = UeberweisungsPruefung.aufDerRechnung(gd, aktive);
        if (aufRechnung == null) {
            return EingangsrechnungPruefhinweise.Bankverbindung.DEAKTIVIERT;
        }
        return aufRechnung.isBestaetigt() ? EingangsrechnungPruefhinweise.Bankverbindung.OK
                : EingangsrechnungPruefhinweise.Bankverbindung.NEU;
    }
}
