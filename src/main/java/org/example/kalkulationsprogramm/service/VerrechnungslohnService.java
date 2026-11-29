package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.Arbeitsgang;
import org.example.kalkulationsprogramm.domain.ArbeitsgangStundensatz;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.StundensatzZusatzkosten;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.UebernahmeErgebnisDto;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.AbteilungVorschlag;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.Einstellungen;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.MitarbeiterLohnZeile;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.MitarbeiterStundenZeile;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.Modus;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.Zusatzkosten;
import org.example.kalkulationsprogramm.repository.ArbeitsgangRepository;
import org.example.kalkulationsprogramm.repository.ArbeitsgangStundensatzRepository;
import org.example.kalkulationsprogramm.service.verrechnungslohn.GemeinkostenZusammenstellung;
import org.example.kalkulationsprogramm.service.verrechnungslohn.MitarbeiterJahr;
import org.example.kalkulationsprogramm.service.verrechnungslohn.MitarbeiterJahrLader;
import org.example.kalkulationsprogramm.service.verrechnungslohn.StundensatzEinstellungenService;
import org.example.kalkulationsprogramm.service.verrechnungslohn.VerrechnungslohnLohnBlock;
import org.example.kalkulationsprogramm.service.verrechnungslohn.VerrechnungslohnStundenBlock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Year;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Stundensatz-Rechner („Was muss meine Stunde kosten?“): setzt Lohn-Block, Stunden-Block,
 * laufende Kosten (BWA oder Belege), Zusatzkosten und die gespeicherten Stellschrauben eines
 * Jahres zum Verkaufspreis je Stunde zusammen und übernimmt ihn auf die Arbeitsgänge.
 *
 * <p>Formel (Fachregel 9 in {@code docs/stundensatz-rechner-api.md}): Selbstkosten je Stunde =
 * (Lohnsumme + laufende Kosten + Zusatzkosten) / verkaufbare Stunden; Wagnis und Gewinn sind
 * Prozent der Selbstkosten; Verkaufspreis = Selbstkosten + Wagnis + Gewinn.</p>
 *
 * <p>Modus RUECKWIRKEND (vergangene Jahre) nutzt Ist-Daten, HOCHRECHNUNG Stammstundenlohn ×
 * Sollstunden und die gespeicherte interne Quote.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VerrechnungslohnService {

    private static final BigDecimal HUNDERT = BigDecimal.valueOf(100);

    private final MitarbeiterJahrLader lader;
    private final VerrechnungslohnLohnBlock lohnBlock;
    private final VerrechnungslohnStundenBlock stundenBlock;
    private final GemeinkostenZusammenstellung gemeinkosten;
    private final StundensatzEinstellungenService einstellungen;
    private final ArbeitsgangRepository arbeitsgangRepository;
    private final ArbeitsgangStundensatzRepository stundensatzRepository;

    @Transactional(readOnly = true)
    public VerrechnungslohnErgebnisDto berechne(int jahr) {
        StundensatzEinstellungenService.Stand stand = einstellungen.lade(jahr);
        VerrechnungslohnErgebnisDto dto = new VerrechnungslohnErgebnisDto();
        dto.setJahr(jahr);
        Modus modus = jahr < Year.now().getValue() ? Modus.RUECKWIRKEND : Modus.HOCHRECHNUNG;
        dto.setModus(modus);

        BigDecimal interneQuote = BigDecimal.valueOf(stand.interneQuoteProzent()).divide(HUNDERT, 4, RoundingMode.HALF_UP);
        VerrechnungslohnLohnBlock.LohnKontext lohnKontext = lohnBlock.kontext(jahr);
        Set<LocalDate> feiertage = stundenBlock.feiertage(jahr);
        BigDecimal lohnsumme = BigDecimal.ZERO;
        BigDecimal stunden = BigDecimal.ZERO;
        for (Mitarbeiter ma : lader.aktiveMenschen()) {
            MitarbeiterJahr mj = lader.lade(ma, jahr, modus);
            MitarbeiterLohnZeile lohn = lohnBlock.berechne(mj, lohnKontext, dto.getDatenLuecken());
            dto.getLohnzeilen().add(lohn);
            lohnsumme = lohnsumme.add(lohn.getGesamtkosten());
            MitarbeiterStundenZeile std = stundenBlock.berechne(mj, feiertage, interneQuote, dto.getDatenLuecken());
            dto.getStundenzeilen().add(std);
            stunden = stunden.add(std.getVerkaeuflicheStunden());
        }
        gemeinkosten.fuelle(dto, jahr, stand.eigeneBetraege());
        BigDecimal zusatz = BigDecimal.ZERO;
        for (StundensatzZusatzkosten z : stand.zusatzkosten()) {
            Zusatzkosten eintrag = new Zusatzkosten();
            eintrag.setId(z.getId());
            eintrag.setBezeichnung(z.getBezeichnung());
            eintrag.setBetragJahr(z.getBetragJahr());
            dto.getZusatzkosten().add(eintrag);
            zusatz = zusatz.add(z.getBetragJahr());
        }
        dto.setLohnsummeGesamt(lohnsumme.setScale(2, RoundingMode.HALF_UP));
        dto.setVerkaeuflicheStundenGesamt(stunden.setScale(2, RoundingMode.HALF_UP));
        dto.setZusatzkostenGesamt(zusatz.setScale(2, RoundingMode.HALF_UP));
        rechneStundensatz(dto, stand, stunden);
        uebernimmEinstellungen(dto, stand);
        return dto;
    }

    private static void rechneStundensatz(VerrechnungslohnErgebnisDto dto, StundensatzEinstellungenService.Stand stand,
                                          BigDecimal stunden) {
        BigDecimal selbstkosten = BigDecimal.ZERO;
        if (stunden.signum() > 0) {
            selbstkosten = dto.getLohnsummeGesamt().add(dto.getGemeinkostenGesamt()).add(dto.getZusatzkostenGesamt())
                    .divide(stunden, 2, RoundingMode.HALF_UP);
        }
        BigDecimal wagnis = selbstkosten.multiply(stand.wagnisProzent()).divide(HUNDERT, 2, RoundingMode.HALF_UP);
        BigDecimal gewinn = selbstkosten.multiply(stand.gewinnProzent()).divide(HUNDERT, 2, RoundingMode.HALF_UP);
        dto.setSelbstkostenProStunde(selbstkosten);
        dto.setWagnisEuroProStunde(wagnis);
        dto.setGewinnEuroProStunde(gewinn);
        dto.setVerkaufspreisProStunde(selbstkosten.add(wagnis).add(gewinn));
    }

    private void uebernimmEinstellungen(VerrechnungslohnErgebnisDto dto, StundensatzEinstellungenService.Stand stand) {
        Einstellungen e = new Einstellungen();
        e.setInterneQuoteProzent(stand.interneQuoteProzent());
        e.setGewinnProzent(stand.gewinnProzent());
        e.setWagnisProzent(stand.wagnisProzent());
        e.setGespeichert(stand.gespeichert());
        dto.setEinstellungen(e);
        for (Abteilung abt : einstellungen.abteilungen()) {
            AbteilungVorschlag vorschlag = new AbteilungVorschlag();
            vorschlag.setAbteilungId(abt.getId());
            vorschlag.setName(abt.getName());
            vorschlag.setAufschlagEuro(stand.aufschlaege().getOrDefault(abt.getId(), BigDecimal.ZERO));
            dto.getAbteilungen().add(vorschlag);
        }
    }

    /**
     * Rechnet mit den gespeicherten Einstellungen und schreibt Verkaufspreis + Aufschlag der
     * Abteilung auf alle Arbeitsgänge für das Jahr. Bereits gespeicherte Angebote und Rechnungen
     * behalten ihre Preise (sie speichern den Satz in ihren Positionen); Zeitbuchungen des Jahres
     * zeigen auf den Satz des Arbeitsgangs und werden in Auswertungen mit dem neuen Satz bewertet.
     */
    @Transactional
    public UebernahmeErgebnisDto uebernehmen(Integer jahr) {
        if (jahr == null || jahr < 2000 || jahr > 2100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte ein Jahr zwischen 2000 und 2100 angeben.");
        }
        VerrechnungslohnErgebnisDto ergebnis = berechne(jahr);
        BigDecimal satz = ergebnis.getVerkaufspreisProStunde();
        if (satz.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Es gibt noch keine verkaufbaren Stunden für "
                    + jahr + ". Bitte zuerst Arbeitszeiten hinterlegen.");
        }
        Map<Long, BigDecimal> aufschlaege = new HashMap<>();
        for (AbteilungVorschlag a : ergebnis.getAbteilungen()) {
            aufschlaege.put(a.getAbteilungId(), a.getAufschlagEuro());
        }
        int aktualisiert = 0;
        for (Arbeitsgang ag : arbeitsgangRepository.findAll()) {
            BigDecimal aufschlag = ag.getAbteilung() != null && ag.getAbteilung().getId() != null
                    ? aufschlaege.getOrDefault(ag.getAbteilung().getId(), BigDecimal.ZERO)
                    : BigDecimal.ZERO;
            BigDecimal agSatz = satz.add(aufschlag).setScale(2, RoundingMode.HALF_UP);
            if (agSatz.signum() <= 0) {
                // Ein zu großer Abschlag darf keinen Null- oder negativen Satz schreiben;
                // @Transactional rollt bereits geschriebene Sätze zurück.
                String abteilung = ag.getAbteilung() != null ? ag.getAbteilung().getName() : "ohne Abteilung";
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Der Abschlag für die Abteilung \""
                        + abteilung + "\" ist zu groß und würde einen Stundensatz von " + agSatz
                        + " € ergeben. Bitte den Abschlag verringern.");
            }
            ArbeitsgangStundensatz eintrag = stundensatzRepository
                    .findTopByArbeitsgangIdAndJahrOrderByIdDesc(ag.getId(), jahr)
                    .orElseGet(ArbeitsgangStundensatz::new);
            eintrag.setArbeitsgang(ag);
            eintrag.setJahr(jahr);
            eintrag.setSatz(agSatz);
            stundensatzRepository.save(eintrag);
            aktualisiert++;
        }
        log.info("[Stundensatz] {} Arbeitsgänge für {} aktualisiert", aktualisiert, jahr);
        return new UebernahmeErgebnisDto(aktualisiert, jahr, satz);
    }
}
