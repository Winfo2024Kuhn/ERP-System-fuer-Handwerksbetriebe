package org.example.kalkulationsprogramm.service.sammelueberweisung;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelueberweisungAnfrage;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelueberweisungVorschauAnfrage;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelueberweisungVorschauDto;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungenJeLieferant;
import org.example.kalkulationsprogramm.service.offeneposten.EingangsrechnungBezahlung;
import org.example.kalkulationsprogramm.service.offeneposten.GezahltBetrag;
import org.example.kalkulationsprogramm.service.offeneposten.RechnungsGenehmigungRecht;
import org.example.kalkulationsprogramm.service.offeneposten.SammelAuswahl;
import org.example.kalkulationsprogramm.service.offeneposten.UeberweisungsPruefung;
import org.example.kalkulationsprogramm.service.wareneingang.RechnungsRueckstellung;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Sammelüberweisung für die Bank (Issue #546): Vorschau der ausgewählten Eingangsrechnungen und die
 * SEPA-Datei (pain.001.001.09) zum Hochladen ins Online-Banking. Mit dem Recht „Genehmigte Rechnungen
 * sehen“ oder „Rechnungen genehmigen“; wer nur „sehen“ hat, für den gibt es nicht genehmigte Rechnungen
 * hier nicht – auch nicht über eine direkte ID.
 *
 * <p>Je Rechnung prüft {@link UeberweisungsPruefung}, ob sie überwiesen werden darf und auf welches Konto;
 * nicht genehmigte Rechnungen, unbestätigte Bankverbindungen und Gutschriften kommen nie in die Datei.
 * Der Betrag ist der mit Skonto, wenn das Ausführungsdatum bis zur Skontofrist reicht, sonst brutto – in
 * der Datei darf er je Rechnung geändert sein. Es wird nichts gespeichert und nichts an eine Bank gesendet;
 * „bezahlt“ setzt erst {@code POST …/bezahlt-sammel}. Nicht sichtbare oder unbekannte Rechnungen werden
 * weggelassen.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SammelueberweisungService {

    public static final String EIGENE_IBAN_FEHLT = SepaAuftraggeber.IBAN_FEHLT;
    public static final String EIGENE_IBAN_UNGUELTIG = SepaAuftraggeber.IBAN_UNGUELTIG;
    public static final String NICHTS_UEBERWEISBAR = "Keine der ausgewählten Rechnungen kann überwiesen werden.";
    static final String NICHT_ERZEUGBAR = "Die Überweisungsdatei konnte nicht erzeugt werden.";
    private static final int MAX_NAME = 70;
    private static final int MAX_ZWECK = 140;
    private static final int MAX_ID = 35;
    private static final DateTimeFormatter KENNUNG = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final LieferantGeschaeftsdokumentRepository repository;
    private final LieferantDokumentZugriffService zugriffService;
    private final RechnungsGenehmigungRecht recht;
    private final BankverbindungenJeLieferant verbindungen;
    private final RechnungsRueckstellung rueckstellung;
    private final FirmeninformationRepository firmeninformationRepository;
    private final SepaSchemaPruefung schemaPruefung;
    private final Clock clock;

    /** Die fertige Datei für den Download. */
    public record Datei(byte[] inhalt, String dateiname) {
    }

    /** Eine geprüfte Rechnung mit Betrag zum Ausführungsdatum. */
    private record Posten(LieferantGeschaeftsdokument gd, UeberweisungsPruefung.Ergebnis pruefung, BigDecimal betrag) {
        boolean ueberweisbar() {
            return pruefung.sperrgrund() == null;
        }
    }

    @Transactional(readOnly = true)
    public SammelueberweisungVorschauDto vorschau(SammelueberweisungVorschauAnfrage anfrage, String token,
            Authentication auth) {
        RechnungsGenehmigungRecht.Sicht sicht = recht.pruefeSehenOderGenehmigen(token, auth);
        List<Long> ids = anfrage == null ? null : anfrage.ids();
        SammelAuswahl.pruefeAnzahl(ids);
        ids.forEach(SammelAuswahl::pruefeId);
        LocalDate datum = SammelAuswahl.pruefeAusfuehrungsdatum(anfrage.ausfuehrungsdatum(), LocalDate.now(clock));
        List<Posten> posten = ermittle(ids, datum, Map.of(), sicht, token, auth);
        SepaAuftraggeber auftraggeber = auftraggeber();
        List<Posten> ueberweisbar = posten.stream().filter(Posten::ueberweisbar).toList();
        return new SammelueberweisungVorschauDto(posten.stream().map(SammelueberweisungService::alsDto).toList(),
                ueberweisbar.size(), summe(ueberweisbar), auftraggeber.name(), auftraggeber.iban(),
                auftraggeber.fehler());
    }

    @Transactional(readOnly = true)
    public Datei datei(SammelueberweisungAnfrage anfrage, String token, Authentication auth) {
        RechnungsGenehmigungRecht.Sicht sicht = recht.pruefeSehenOderGenehmigen(token, auth);
        List<SammelueberweisungAnfrage.Posten> auswahl = anfrage == null ? null : anfrage.posten();
        SammelAuswahl.pruefeAnzahl(auswahl);
        Map<Long, BigDecimal> betraege = new LinkedHashMap<>();
        for (SammelueberweisungAnfrage.Posten p : auswahl) {
            SammelAuswahl.pruefeId(p == null ? null : p.id());
            if (p.betrag() != null) {
                betraege.put(p.id(), GezahltBetrag.pruefe(p.betrag(), GezahltBetrag.MELDUNG_JE_RECHNUNG));
            }
        }
        LocalDate datum = SammelAuswahl.pruefeAusfuehrungsdatum(anfrage.ausfuehrungsdatum(), LocalDate.now(clock));
        SepaAuftraggeber auftraggeber = auftraggeber();
        if (auftraggeber.fehler() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, auftraggeber.fehler());
        }
        List<Long> ids = auswahl.stream().map(SammelueberweisungAnfrage.Posten::id).toList();
        List<Posten> ueberweisbar = ermittle(ids, datum, betraege, sicht, token, auth).stream()
                .filter(Posten::ueberweisbar).toList();
        if (ueberweisbar.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, NICHTS_UEBERWEISBAR);
        }
        ueberweisbar.forEach(p -> GezahltBetrag.pruefeHoechstensRechnung(p.betrag(), p.gd(), sicht));
        byte[] xml = SepaXmlSchreiber.schreibe(auftrag(auftraggeber, datum, ueberweisbar));
        try {
            schemaPruefung.pruefe(xml);
        } catch (IllegalStateException e) {
            log.error("Erzeugte Sammelüberweisung entspricht nicht dem Schema: {}", e.getCause() == null
                    ? e.getMessage() : e.getCause().getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, NICHT_ERZEUGBAR);
        }
        return new Datei(xml, "Sammelueberweisung_" + datum + ".xml");
    }

    /** Lädt die sichtbaren Rechnungen in der Reihenfolge der Auswahl (doppelte IDs einmal) und prüft sie. */
    private List<Posten> ermittle(List<Long> ids, LocalDate datum, Map<Long, BigDecimal> geaendert,
            RechnungsGenehmigungRecht.Sicht sicht, String token, Authentication auth) {
        Set<LieferantDokumentTyp> sichtbar = zugriffService.sichtbareTypen(token, auth)
                .orElseGet(() -> EnumSet.noneOf(LieferantDokumentTyp.class));
        Map<Long, LieferantGeschaeftsdokument> geladen = repository.findAllById(new LinkedHashSet<>(ids)).stream()
                .filter(gd -> sicht.zeigt(gd) && EingangsrechnungBezahlung.istSichtbar(gd, sichtbar))
                .collect(Collectors.toMap(LieferantGeschaeftsdokument::getId, Function.identity(), (a, b) -> a));
        Map<Long, List<LieferantBankverbindung>> jeLieferant = verbindungen.fuer(geladen.values());
        Set<Long> zurueckgestellt = rueckstellung.fuer(geladen.values()).keySet();
        List<Posten> posten = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(ids)) {
            LieferantGeschaeftsdokument gd = geladen.get(id);
            if (gd == null) {
                continue;
            }
            var pruefung = UeberweisungsPruefung.pruefe(gd, BankverbindungenJeLieferant.aktiveFuer(jeLieferant, gd),
                    zurueckgestellt.contains(id));
            BigDecimal betrag = geaendert.containsKey(id) ? geaendert.get(id) : gd.vorschlagGezahlt(datum);
            posten.add(new Posten(gd, pruefung, betrag));
        }
        return posten;
    }

    private SepaAuftraggeber auftraggeber() {
        return SepaAuftraggeber.aus(firmeninformationRepository.findFirmeninformation().orElse(null));
    }

    private SepaAuftrag auftrag(SepaAuftraggeber auftraggeber, LocalDate datum, List<Posten> posten) {
        LocalDateTime jetzt = LocalDateTime.now(clock);
        String kennung = "SU" + KENNUNG.format(jetzt) + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        List<SepaAuftrag.Ueberweisung> ueberweisungen = posten.stream().map(p -> new SepaAuftrag.Ueberweisung(
                endeZuEndeId(p.gd()), p.betrag(), empfaenger(p), p.pruefung().konto().getIban(),
                p.pruefung().konto().getBic(), verwendungszweck(p.gd()))).toList();
        return new SepaAuftrag(kennung.toUpperCase(), jetzt, datum, auftraggeber.name(), auftraggeber.iban(),
                auftraggeber.bic(), ueberweisungen);
    }

    private static SammelueberweisungVorschauDto.Posten alsDto(Posten p) {
        LieferantGeschaeftsdokument gd = p.gd();
        LieferantBankverbindung konto = p.pruefung().konto();
        BigDecimal brutto = gd.getBetragBrutto();
        boolean mitSkonto = p.betrag() != null && brutto != null && p.betrag().compareTo(brutto) < 0;
        return new SammelueberweisungVorschauDto.Posten(gd.getId(), lieferantName(gd), gd.getDokumentNummer(),
                p.betrag(), mitSkonto, konto == null ? null : konto.getIban(),
                konto == null ? null : empfaenger(p), verwendungszweck(gd), p.pruefung().sperrgrund(), brutto,
                gd.betragMitSkonto(), gd.hatSkonto() ? gd.getSkontoProzent() : null, gd.skontoFrist());
    }

    private static BigDecimal summe(List<Posten> posten) {
        return posten.stream().map(Posten::betrag).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Kontoinhaber, sonst Lieferantenname – auf den SEPA-Zeichensatz gebracht, höchstens 70 Zeichen. */
    private static String empfaenger(Posten p) {
        LieferantBankverbindung konto = p.pruefung().konto();
        String name = SepaText.bereinige(konto == null ? null : konto.getKontoinhaber(), MAX_NAME);
        if (name == null) {
            name = SepaText.bereinige(lieferantName(p.gd()), MAX_NAME);
        }
        return name == null ? "Lieferant" : name;
    }

    /** Rechnungsnummer + „ Kd-Nr &lt;eigene Kundennummer&gt;“, höchstens 140 Zeichen. */
    static String verwendungszweck(LieferantGeschaeftsdokument gd) {
        Lieferanten lieferant = gd.getDokument() == null ? null : gd.getDokument().getLieferant();
        String kundennummer = lieferant == null ? null : lieferant.getEigeneKundennummer();
        String nummer = gd.getDokumentNummer() == null || gd.getDokumentNummer().isBlank() ? "Rechnung"
                : gd.getDokumentNummer().strip();
        String zweck = kundennummer == null || kundennummer.isBlank() ? nummer
                : nummer + " Kd-Nr " + kundennummer.strip();
        return SepaText.bereinige(zweck, MAX_ZWECK);
    }

    /** Die Rechnungsnummer als Kennung je Überweisung (EPC: nicht mit „/“ beginnen, kein „//“). */
    private static String endeZuEndeId(LieferantGeschaeftsdokument gd) {
        String id = SepaText.bereinige(gd.getDokumentNummer(), MAX_ID);
        return id == null || id.startsWith("/") || id.contains("//") ? null : id;
    }

    private static String lieferantName(LieferantGeschaeftsdokument gd) {
        Lieferanten lieferant = gd.getDokument() == null ? null : gd.getDokument().getLieferant();
        return lieferant == null ? null : lieferant.getLieferantenname();
    }
}
