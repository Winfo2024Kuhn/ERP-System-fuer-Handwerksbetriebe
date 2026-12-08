package org.example.kalkulationsprogramm.mapper;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.BelegPosition;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.BelegPositionRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.service.BelegVorschlagService;
import org.example.kalkulationsprogramm.service.beleg.BelegListenZusatz;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Beleg → {@link BelegDto.Response}. Zwei Sichten:
 * <ul>
 * <li><b>Einzelsicht</b> ({@link #toDto(Beleg)}): mit Positionen (bei Aufteilung Firma/Privat), Kostenstellen-
 * Aufteilung, Kontierungs-Vorschlägen und verknüpfter Eingangsrechnung – lädt dafür nach.</li>
 * <li><b>Liste</b> ({@link #toListenDto}): ohne Positionen, Aufteilung und Vorschläge und ohne Abfrage je Zeile; was
 * die Zeile braucht, hat der Aufrufer für die ganze Seite gesammelt ({@link BelegListenZusatz}).</li>
 * </ul>
 * Muss in einer Lese-Transaktion laufen (verknüpfte Daten werden nachgeladen).
 */
@Component
@RequiredArgsConstructor
public class BelegMapper {

    private final LieferantDokumentRepository lieferantDokumentRepository;
    private final KostenstelleRepository kostenstelleRepository;
    private final SachkontoRepository sachkontoRepository;
    private final BelegPositionRepository belegPositionRepository;
    private final BelegKostenstellenAnteilRepository belegKostenstellenAnteilRepository;
    private final BelegVorschlagService vorschlagService;

    /** Einzelsicht mit Positionen – für Detail-Ansichten und die Antwort direkt nach dem Hochladen. */
    public BelegDto.Response toDto(Beleg b) {
        return toDto(b, true);
    }

    /** Listenzeile ohne Abfrage je Zeile (siehe Klassenkommentar). */
    public BelegDto.Response toListenDto(Beleg b, BelegListenZusatz zusatz) {
        return toDto(b, false,
                istEingangsrechnung(b) ? zusatz.eingangsrechnungen().get(b.getId()) : null,
                bezeichnung(zusatz.kostenstellen(), b.getKiVorgeschlagenerKostenstelleId()),
                bezeichnung(zusatz.sachkonten(), b.getKiVorgeschlagenerSachkontoId()));
    }

    /**
     * @param mitPositionen {@code false} für die kleine Handy-Liste: ohne Positionen, Aufteilung und Vorschläge
     */
    public BelegDto.Response toDto(Beleg b, boolean mitPositionen) {
        // Verknüpfte Eingangsrechnung per Abfrage auf lieferant_dokument(beleg_id).
        LieferantGeschaeftsdokument eingangsrechnung = istEingangsrechnung(b)
                ? lieferantDokumentRepository.findByBelegId(b.getId()).map(d -> d.getGeschaeftsdaten()).orElse(null)
                : null;
        String kiKostenstelle = b.getKiVorgeschlagenerKostenstelleId() != null
                ? kostenstelleRepository.findById(b.getKiVorgeschlagenerKostenstelleId())
                        .map(Kostenstelle::getBezeichnung).orElse(null)
                : null;
        String kiSachkonto = b.getKiVorgeschlagenerSachkontoId() != null
                ? sachkontoRepository.findById(b.getKiVorgeschlagenerSachkontoId())
                        .map(Sachkonto::getBezeichnung).orElse(null)
                : null;
        return toDto(b, mitPositionen, eingangsrechnung, kiKostenstelle, kiSachkonto);
    }

    private static String bezeichnung(Map<Long, String> bezeichnungen, Long id) {
        return id != null ? bezeichnungen.get(id) : null;
    }

    /** Nur als Rechnung/Gutschrift erkannte Belege haben eine verknüpfte Eingangsrechnung. */
    private static boolean istEingangsrechnung(Beleg b) {
        return b.getDokumentTyp() == LieferantDokumentTyp.RECHNUNG
                || b.getDokumentTyp() == LieferantDokumentTyp.GUTSCHRIFT;
    }

    private BelegDto.Response toDto(Beleg b, boolean mitPositionen, LieferantGeschaeftsdokument eingangsrechnung,
            String kiKostenstelle, String kiSachkonto) {
        // Vorschläge nur in der Einzelsicht: Lieferanten-Historie und Stammdaten-Abfragen wären in Listen N+1.
        BelegVorschlagService.Vorschlaege vorschlaege = mitPositionen
                ? vorschlagService.ermittle(b) : new BelegVorschlagService.Vorschlaege(null, null);
        return BelegDto.Response.builder()
                .id(b.getId())
                .quelle(b.getQuelle() != null ? b.getQuelle().name() : null)
                .gegenpartei(b.getGegenpartei())
                .ausgangsrechnungId(b.getAusgangsrechnungId())
                .kiZahlungsart(b.getKiZahlungsart())
                .kiBelegdatum(b.getKiBelegdatum())
                .kiBetragBrutto(b.getKiBetragBrutto())
                .kiKostenkontoHinweis(b.getKiKostenkontoHinweis())
                .vorschlagSachkonto(toVorschlagDto(vorschlaege.sachkonto()))
                .vorschlagKostenstelle(toVorschlagDto(vorschlaege.kostenstelle()))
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
                .kostenstelleId(b.getKostenstelle() != null ? b.getKostenstelle().getId() : null)
                .kostenstelleBezeichnung(b.getKostenstelle() != null ? b.getKostenstelle().getBezeichnung() : null)
                .kostenstelleTyp(b.getKostenstelle() != null && b.getKostenstelle().getTyp() != null
                        ? b.getKostenstelle().getTyp().name() : null)
                .kostenstelleIstFixkosten(b.getKostenstelle() != null
                        ? b.getKostenstelle().isIstFixkosten() : null)
                .kiVorgeschlagenerLieferant(b.getKiVorgeschlagenerLieferant())
                .kiConfidence(b.getKiConfidence())
                .kiVorgeschlagenerKostenstelleId(b.getKiVorgeschlagenerKostenstelleId())
                .kiVorgeschlagenerKostenstelleBezeichnung(kiKostenstelle)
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
                        ? Boolean.TRUE.equals(eingangsrechnung.getBezahlt()) : null)
                .eingangsrechnungBezahltAm(eingangsrechnung != null ? eingangsrechnung.getBezahltAm() : null)
                .aufteilungsModus(b.getAufteilungsModus() != null ? b.getAufteilungsModus().name() : null)
                .betragFirmaNetto(b.getBetragFirmaNetto())
                .betragFirmaBrutto(b.getBetragFirmaBrutto())
                .betragFirmaMwst(b.getBetragFirmaMwst())
                .positionen(mitPositionen && b.getAufteilungsModus() == BelegAufteilungsModus.TEILWEISE
                        ? toPositionResponse(belegPositionRepository.findByBelegIdOrderBySortierungAsc(b.getId()))
                        : Collections.emptyList())
                // Aufteilung auf Kostenstellen nur in der Einzelsicht (N+1-Schutz für Listen).
                .kostenstellenSplits(mitPositionen
                        ? toSplitsDto(belegKostenstellenAnteilRepository.findByBelegId(b.getId()))
                        : Collections.emptyList())
                .laufendeNummer(b.getLaufendeNummer())
                .festgeschrieben(b.istFestgeschrieben())
                .festgeschriebenAm(b.getFestgeschriebenAm())
                .stornoFuerBelegId(b.getStornoFuerBelegId())
                .storniertDurchBelegId(b.getStorniertDurchBelegId())
                .storniertAm(b.getStorniertAm())
                .stornoGrund(b.getStornoGrund())
                .dateiHash(b.getDateiHash())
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

    private static List<BelegDto.KostenstellenSplitDto> toSplitsDto(List<BelegKostenstellenAnteil> anteile) {
        if (anteile == null || anteile.isEmpty()) {
            return Collections.emptyList();
        }
        return anteile.stream()
                .map(a -> BelegDto.KostenstellenSplitDto.builder()
                        .id(a.getId())
                        .kostenstelleId(a.getKostenstelle() != null ? a.getKostenstelle().getId() : null)
                        .kostenstelleBezeichnung(a.getKostenstelle() != null
                                ? a.getKostenstelle().getBezeichnung() : null)
                        .kostenstelleIstFixkosten(a.getKostenstelle() != null
                                ? a.getKostenstelle().isIstFixkosten() : null)
                        .prozent(a.getProzent())
                        .absoluterBetrag(a.getAbsoluterBetrag())
                        .berechneterBetrag(a.getBerechneterBetrag())
                        .beschreibung(a.getBeschreibung())
                        .streckungJahre(a.getStreckungJahre())
                        .streckungStartJahr(a.getStreckungStartJahr())
                        .build())
                .toList();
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
