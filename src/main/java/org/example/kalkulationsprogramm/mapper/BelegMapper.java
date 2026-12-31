package org.example.kalkulationsprogramm.mapper;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegPosition;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegAnhangRepository;
import org.example.kalkulationsprogramm.repository.BelegPositionRepository;
import org.example.kalkulationsprogramm.service.BelegVorschlagService;
import org.example.kalkulationsprogramm.service.beleg.BelegAnhaenge;
import org.example.kalkulationsprogramm.service.beleg.BelegListenZusatz;
import org.example.kalkulationsprogramm.service.beleg.BelegPlatz;
import org.example.kalkulationsprogramm.service.beleg.BelegZusatzLader;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Beleg → {@link BelegDto.Response}. Zwei Sichten:
 * <ul>
 * <li><b>Einzelsicht</b> ({@link #toDto(Beleg)}): mit Positionen (bei Aufteilung Firma/Privat), Vorschlag fürs
 * Sachkonto und Anhängen – lädt dafür nach.</li>
 * <li><b>Liste</b> ({@link #toListenDto}): ohne Positionen, Vorschlag und Anhänge und ohne Abfrage je Zeile; was
 * die Zeile braucht, hat der Aufrufer für die ganze Seite gesammelt ({@link BelegListenZusatz}).</li>
 * </ul>
 * Muss in einer Lese-Transaktion laufen (verknüpfte Daten werden nachgeladen).
 */
@Component
@RequiredArgsConstructor
public class BelegMapper {

    private final BelegPositionRepository belegPositionRepository;
    private final BelegVorschlagService vorschlagService;
    private final BelegZusatzLader zusatzLader;
    private final BelegAnhangRepository anhangRepository;

    /** Einzelsicht mit Positionen – für Detail-Ansichten und die Antwort direkt nach dem Hochladen. */
    public BelegDto.Response toDto(Beleg b) {
        return toDto(b, true, zusatzLader.lade(List.of(b)));
    }

    /** Listenzeile ohne Abfrage je Zeile (siehe Klassenkommentar). */
    public BelegDto.Response toListenDto(Beleg b, BelegListenZusatz zusatz) {
        return toDto(b, false, zusatz);
    }

    private static String bezeichnung(Map<Long, String> bezeichnungen, Long id) {
        return id != null ? bezeichnungen.get(id) : null;
    }

    private BelegDto.Response toDto(Beleg b, boolean einzeln, BelegListenZusatz zusatz) {
        LieferantGeschaeftsdokument eingangsrechnung = zusatz.eingangsrechnungen().get(b.getId());
        String kiSachkonto = bezeichnung(zusatz.sachkonten(), b.getKiVorgeschlagenerSachkontoId());
        // Vorschlag nur in der Einzelsicht: Lieferanten-Historie und Stammdaten-Abfragen wären in Listen N+1.
        BelegVorschlagService.Vorschlag vorschlag = einzeln ? vorschlagService.sachkonto(b) : null;
        return BelegDto.Response.builder()
                .id(b.getId())
                .quelle(b.getQuelle() != null ? b.getQuelle().name() : null)
                .gegenpartei(b.getGegenpartei())
                .ausgangsrechnungId(b.getAusgangsrechnungId())
                .kiZahlungsart(b.getKiZahlungsart())
                .kiBelegdatum(b.getKiBelegdatum())
                .kiBetragBrutto(b.getKiBetragBrutto())
                .kiKostenkontoHinweis(b.getKiKostenkontoHinweis())
                .vorschlagSachkonto(toVorschlagDto(vorschlag))
                .belegKategorie(b.getBelegKategorie() != null ? b.getBelegKategorie().name() : null)
                .dokumentTyp(b.getDokumentTyp() != null ? b.getDokumentTyp().name() : null)
                .istUmbuchung(Boolean.TRUE.equals(b.getIstUmbuchung()))
                .status(b.getStatus() != null ? b.getStatus().name() : null)
                .kiAnalyseStatus(b.getKiAnalyseStatus() != null ? b.getKiAnalyseStatus().name() : null)
                .belegDatum(b.getBelegDatum())
                .belegNummer(b.getBelegNummer())
                .beschreibung(b.getBeschreibung())
                .betragNetto(b.getBetragNetto())
                .betragBrutto(b.getBetragBrutto())
                .mwstSatz(b.getMwstSatz())
                .zahlungsart(b.getZahlungsart())
                .lieferantId(b.getLieferant() != null ? b.getLieferant().getId() : null)
                .lieferantName(b.getLieferant() != null ? b.getLieferant().getLieferantenname() : null)
                .sachkontoId(b.getSachkonto() != null ? b.getSachkonto().getId() : null)
                .sachkontoBezeichnung(b.getSachkonto() != null ? b.getSachkonto().getBezeichnung() : null)
                .sachkontoNummer(b.getSachkonto() != null ? b.getSachkonto().getNummer() : null)
                .sachkontoTyp(b.getSachkonto() != null && b.getSachkonto().getKontoTyp() != null
                        ? b.getSachkonto().getKontoTyp().name() : null)
                .kiVorgeschlagenerLieferant(b.getKiVorgeschlagenerLieferant())
                .kiConfidence(b.getKiConfidence())
                .kiVorgeschlagenerSachkontoId(b.getKiVorgeschlagenerSachkontoId())
                .kiVorgeschlagenerSachkontoBezeichnung(kiSachkonto)
                .kiKostenkontoConfidence(b.getKiKostenkontoConfidence())
                .kiKostenkontoBegruendung(b.getKiKostenkontoBegruendung())
                .kiFehlerText(b.getKiFehlerText())
                .originalDateiname(b.getOriginalDateiname())
                .mimeType(b.getMimeType())
                .uploadDatum(b.getUploadDatum())
                .uploadedById(b.getUploadedBy() != null ? b.getUploadedBy().getId() : null)
                .uploadedByName(mitarbeiterName(b.getUploadedBy()))
                .validiertAm(b.getValidiertAm())
                .validiertVonId(b.getValidiertVon() != null ? b.getValidiertVon().getId() : null)
                .validiertVonName(mitarbeiterName(b.getValidiertVon()))
                .notiz(b.getNotiz())
                .eingangsrechnungId(eingangsrechnung != null ? eingangsrechnung.getId() : null)
                .eingangsrechnungBezahlt(eingangsrechnung != null
                        ? Boolean.valueOf(Boolean.TRUE.equals(eingangsrechnung.getBezahlt())) : b.getBezahlt())
                .eingangsrechnungBezahltAm(eingangsrechnung != null
                        ? eingangsrechnung.getBezahltAm() : b.getBezahltAm())
                .zahlstandVorschlag(zusatz.zahlstandVorschlaege().get(b.getId()))
                .vorhandenesDokument(einzeln ? zusatz.vorhandene().get(b.getId()) : null)
                .aufteilungsModus(b.getAufteilungsModus() != null ? b.getAufteilungsModus().name() : null)
                .betragFirmaNetto(b.getBetragFirmaNetto())
                .betragFirmaBrutto(b.getBetragFirmaBrutto())
                .betragFirmaMwst(b.getBetragFirmaMwst())
                .positionen(einzeln && b.getAufteilungsModus() == BelegAufteilungsModus.TEILWEISE
                        ? toPositionResponse(belegPositionRepository.findByBelegIdOrderBySortierungAsc(b.getId()))
                        : Collections.emptyList())
                .laufendeNummer(b.getLaufendeNummer())
                .festgeschrieben(b.istFestgeschrieben())
                .festgeschriebenAm(b.getFestgeschriebenAm())
                .stornoFuerBelegId(b.getStornoFuerBelegId())
                .storniertDurchBelegId(b.getStorniertDurchBelegId())
                .storniertAm(b.getStorniertAm())
                .stornoGrund(b.getStornoGrund())
                .dateiHash(b.getDateiHash())
                .seite(BelegPlatz.Seite.von(b).name())
                .platz(zusatz.plaetze().get(b.getId()).name())
                .zuordnung(zusatz.zuordnungen().get(b.getId()))
                .anhaenge(einzeln ? BelegAnhaenge.alsDto(anhangRepository.findByBelegIdOrderByIdAsc(b.getId()))
                        : List.of())
                .build();
    }

    private static BelegDto.VorschlagDto toVorschlagDto(BelegVorschlagService.Vorschlag vorschlag) {
        if (vorschlag == null) return null;
        return BelegDto.VorschlagDto.builder()
                .id(vorschlag.id())
                .nummer(vorschlag.nummer())
                .bezeichnung(vorschlag.bezeichnung())
                .quelle(vorschlag.quelle().name())
                .begruendung(vorschlag.begruendung())
                .build();
    }

    private static List<BelegDto.PositionResponse> toPositionResponse(List<BelegPosition> positionen) {
        return positionen.stream()
                .map(p -> BelegDto.PositionResponse.builder()
                        .id(p.getId())
                        .sortierung(p.getSortierung())
                        .beschreibung(p.getBeschreibung())
                        .menge(p.getMenge())
                        .einheit(p.getEinheit())
                        .einzelpreis(p.getEinzelpreis())
                        .betragNetto(p.getBetragNetto())
                        .betragBrutto(p.getBetragBrutto())
                        .mwstSatz(p.getMwstSatz())
                        .istFuerFirma(p.isIstFuerFirma())
                        .build())
                .toList();
    }

    private static String mitarbeiterName(Mitarbeiter m) {
        if (m == null) return null;
        String v = m.getVorname() != null ? m.getVorname() : "";
        String n = m.getNachname() != null ? m.getNachname() : "";
        return (v + " " + n).trim();
    }
}
