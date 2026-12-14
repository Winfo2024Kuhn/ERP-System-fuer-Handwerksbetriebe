package org.example.kalkulationsprogramm.service.teamkalender;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.SichtBereich;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.dto.TeamAbwesenheitDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.example.kalkulationsprogramm.service.WerktageRechner;
import org.example.kalkulationsprogramm.service.sichtregel.SichtBetrachterErmittlung;
import org.example.kalkulationsprogramm.service.sichtregel.SichtRegeln;
import org.example.kalkulationsprogramm.service.sichtregel.SichtRegeln.Sichten;
import org.example.kalkulationsprogramm.service.teamkalender.AbwesenheitsBloecke.Block;
import org.example.kalkulationsprogramm.service.teamkalender.AbwesenheitsBloecke.Tag;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * Abwesenheiten aller Mitarbeiter für den Team-Kalender ({@code GET /api/abwesenheit/team}).
 *
 * <p>Eine Zeile je Abwesenheitstag, sortiert nach Datum, dann Name. Jeder Tag trägt den
 * zusammenhängenden Block, zu dem er gehört (Regeln in {@link AbwesenheitsBloecke}),
 * dazu Antrag, Antrags-Status und Notiz. Wer was sieht, entscheiden die Sichtregeln aus
 * Einstellungen → Kalender ({@link SichtRegeln}, gleich für PC und Handy): Ohne Recht auf
 * {@link SichtBereich#KALENDER_KRANKHEIT} wird Krankheit zu {@code ABWESEND} ohne Notiz, Antrag
 * und Antrags-Status (Block und Tageszahl bleiben); ohne Recht auf Urlaub bzw. Fortbildung und
 * Zeitausgleich fehlt der Tag ganz. Die eigenen Tage sieht jeder im Klartext. Blöcke werden
 * über den sichtbaren Typ gebildet, ausgeblendete Tage zählen nicht mit.
 *
 * <p>Damit ein Block nicht am Rand der Abfrage abgeschnitten wird, lädt der Dienst
 * {@value #POLSTER_TAGE} Tage vor {@code von} und nach {@code bis} mit, liefert aber nur
 * Tage in {@code von..bis}. Ein Monat Polster deckt übliche Urlaube und Krankmeldungen
 * ab und hält die Abfrage klein; noch längere Blöcke ohne Antrag enden am Polsterrand
 * (Blöcke mit Antrag nicht, deren Zeitraum kommt aus dem Antrag – nur
 * {@code tageImBlock} zählt dann die Tage im gepolsterten Zeitraum).
 *
 * <p>Ohne eigene Transaktion: Mitarbeiter und Antrag kommen per JOIN FETCH mit, und
 * {@link FeiertagService} lädt fehlende Feiertage in eigenen kurzen Transaktionen.
 */
@Service
@RequiredArgsConstructor
public class TeamAbwesenheiten {

    /** Polster um die Abfrage, damit Blöcke über den Rand vollständig erkannt werden. */
    static final int POLSTER_TAGE = 31;

    static final String TYP_ABWESEND = "ABWESEND";
    static final String MELDUNG_DATUM = "Bitte ein gültiges Datum angeben.";
    static final String MELDUNG_REIHENFOLGE = "‚Bis‘ darf nicht vor ‚Von‘ liegen.";
    static final String MELDUNG_ZU_LANG = "Bitte höchstens ein Jahr auf einmal abfragen.";
    static final String MELDUNG_JAHR = "Bitte ein Datum zwischen 2000 und 2100 angeben.";

    /**
     * Höchstens so viele Tage (beide Grenzen inklusive) je Abfrage. Ein Kalenderjahr plus
     * Luft für Ansichten über den Jahreswechsel; mehr braucht kein Kalender, und jedes
     * weitere Jahr kann im {@link FeiertagService} ein Nachladen der Feiertage auslösen.
     */
    static final int MAX_TAGE = 400;
    static final int ERSTES_JAHR = 2000;
    static final int LETZTES_JAHR = 2100;

    private static final Comparator<TeamAbwesenheitDto> REIHENFOLGE = Comparator
            .comparing(TeamAbwesenheitDto::datum)
            .thenComparing(TeamAbwesenheitDto::mitarbeiterName)
            .thenComparing(TeamAbwesenheitDto::id);

    private final AbwesenheitRepository abwesenheitRepository;
    private final WerktageRechner werktageRechner;
    private final SichtBetrachterErmittlung sichtBetrachterErmittlung;
    private final SichtRegeln sichtRegeln;

    /**
     * Abwesenheitstage im Zeitraum (beide Grenzen inklusive) aus Sicht des Angemeldeten.
     *
     * <p>Geprüft wird vor jedem Laden und Polstern: gültiges Datum, Jahr zwischen
     * {@value #ERSTES_JAHR} und {@value #LETZTES_JAHR}, {@code bis} nicht vor {@code von},
     * höchstens {@value #MAX_TAGE} Tage.
     *
     * @throws UngueltigeEingabeException wenn eine dieser Prüfungen scheitert
     */
    public List<TeamAbwesenheitDto> fuerZeitraum(String von, String bis, Authentication authentication) {
        LocalDate vonDatum = datum(von);
        LocalDate bisDatum = datum(bis);
        pruefeZeitraum(vonDatum, bisDatum);
        LocalDate ladenVon = vonDatum.minusDays(POLSTER_TAGE);
        LocalDate ladenBis = bisDatum.plusDays(POLSTER_TAGE);

        Sichten sicht = sichtRegeln.fuer(sichtBetrachterErmittlung.aus(authentication));
        List<Abwesenheit> abwesenheiten = abwesenheitRepository.findFuerTeamkalender(ladenVon, ladenBis).stream()
                .filter(a -> darfTagSehen(a, sicht))
                .toList();
        List<Tag> tage = abwesenheiten.stream().map(a -> alsTag(a, sicht)).toList();
        Map<Long, Block> bloecke = AbwesenheitsBloecke.bilde(tage,
                werktageRechner.werktagOhneFeiertag(ladenVon, ladenBis));

        return abwesenheiten.stream()
                .filter(a -> !a.getDatum().isBefore(vonDatum) && !a.getDatum().isAfter(bisDatum))
                .map(a -> alsDto(a, sicht, bloecke.get(a.getId())))
                .sorted(REIHENFOLGE)
                .toList();
    }

    /** Urlaub und Fortbildung/Zeitausgleich ohne Recht fehlen ganz; Krankheit bleibt (als „abwesend“). */
    private static boolean darfTagSehen(Abwesenheit a, Sichten sicht) {
        return switch (a.getTyp()) {
            case URLAUB -> sicht.darfSehen(SichtBereich.KALENDER_URLAUB, mitarbeiterId(a));
            case FORTBILDUNG, ZEITAUSGLEICH ->
                    sicht.darfSehen(SichtBereich.KALENDER_FORTBILDUNG_ZEITAUSGLEICH, mitarbeiterId(a));
            case KRANKHEIT -> true;
        };
    }

    private static void pruefeZeitraum(LocalDate von, LocalDate bis) {
        if (!imErlaubtenJahr(von) || !imErlaubtenJahr(bis)) {
            throw new UngueltigeEingabeException(MELDUNG_JAHR);
        }
        if (bis.isBefore(von)) {
            throw new UngueltigeEingabeException(MELDUNG_REIHENFOLGE);
        }
        if (ChronoUnit.DAYS.between(von, bis) + 1 > MAX_TAGE) {
            throw new UngueltigeEingabeException(MELDUNG_ZU_LANG);
        }
    }

    private static boolean imErlaubtenJahr(LocalDate datum) {
        return datum.getYear() >= ERSTES_JAHR && datum.getYear() <= LETZTES_JAHR;
    }

    private static LocalDate datum(String text) {
        if (text == null) {
            throw new UngueltigeEingabeException(MELDUNG_DATUM);
        }
        try {
            return LocalDate.parse(text.strip());
        } catch (DateTimeParseException e) {
            throw new UngueltigeEingabeException(MELDUNG_DATUM);
        }
    }

    private static Tag alsTag(Abwesenheit a, Sichten sicht) {
        Urlaubsantrag antrag = a.getUrlaubsantrag();
        return new Tag(a.getId(), mitarbeiterId(a), a.getDatum(), sichtbarerTyp(a, sicht),
                antrag != null ? antrag.getId() : null,
                antrag != null ? antrag.getVonDatum() : null,
                antrag != null ? antrag.getBisDatum() : null);
    }

    private static TeamAbwesenheitDto alsDto(Abwesenheit a, Sichten sicht, Block block) {
        Long mitarbeiterId = mitarbeiterId(a);
        String typ = sichtbarerTyp(a, sicht);
        // Bei „abwesend“ verraten weder Notiz noch Antrag den Grund (Datensparsamkeit).
        boolean verborgen = TYP_ABWESEND.equals(typ);
        Urlaubsantrag antrag = verborgen ? null : a.getUrlaubsantrag();
        return new TeamAbwesenheitDto(
                a.getId(),
                a.getDatum(),
                typ,
                a.getStunden(),
                mitarbeiterId != null ? mitarbeiterId : 0L,
                name(a.getMitarbeiter()),
                block.von(),
                block.bis(),
                block.tage(),
                antrag != null ? antrag.getId() : null,
                antrag != null && antrag.getStatus() != null ? antrag.getStatus().name() : null,
                verborgen ? null : notiz(a.getNotiz()));
    }

    private static String sichtbarerTyp(Abwesenheit a, Sichten sicht) {
        if (a.getTyp() == AbwesenheitsTyp.KRANKHEIT
                && !sicht.darfSehen(SichtBereich.KALENDER_KRANKHEIT, mitarbeiterId(a))) {
            return TYP_ABWESEND;
        }
        return a.getTyp().name();
    }

    private static Long mitarbeiterId(Abwesenheit a) {
        return a.getMitarbeiter() != null ? a.getMitarbeiter().getId() : null;
    }

    private static String name(Mitarbeiter m) {
        return m != null ? m.getVorname() + " " + m.getNachname() : "Unbekannt";
    }

    private static String notiz(String notiz) {
        return notiz == null || notiz.isBlank() ? null : notiz;
    }
}
