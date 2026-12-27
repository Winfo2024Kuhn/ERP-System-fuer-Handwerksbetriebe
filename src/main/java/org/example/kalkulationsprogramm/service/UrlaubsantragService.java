package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.*;
import org.example.kalkulationsprogramm.repository.*;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.KrankheitstagZuordnung;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.KrankheitstageEintragen;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.UrlaubBeiKrankheit;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.example.kalkulationsprogramm.dto.AntragDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.UrlaubsentscheidungDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class UrlaubsantragService {

    private final UrlaubsantragRepository repository;
    private final AntragSperre antragSperre;
    private final MitarbeiterRepository mitarbeiterRepository;
    private final AbwesenheitRepository abwesenheitRepository;
    private final FeiertagService feiertagService;
    private final WerktageRechner werktageRechner;
    private final ZeitkontoService zeitkontoService;
    private final MonatsSaldoService monatsSaldoService;
    private final TagesSollService tagesSollService;
    private final LangzeitkrankmeldungService langzeitkrankmeldungService;
    private final UrlaubskontoService urlaubskontoService;
    private final UrlaubsantragPush push;
    private final KrankheitstagZuordnung krankheitstagZuordnung;
    private final UrlaubBeiKrankheit urlaubBeiKrankheit;
    private final KrankheitstageEintragen krankheitstageEintragen;

    /**
     * Erstellt einen neuen Urlaubsantrag.
     */
    @Transactional
    public Urlaubsantrag createAntrag(Long mitarbeiterId, LocalDate von, LocalDate bis, String bemerkung,
            Urlaubsantrag.Typ typ) {
        pruefeZeitraum(von, bis);
        Mitarbeiter mitarbeiter = mitarbeiterRepository.findById(mitarbeiterId)
                .orElseThrow(() -> new IllegalArgumentException("Mitarbeiter nicht gefunden"));

        boolean istGf = Boolean.TRUE.equals(mitarbeiter.getIstGeschaeftsfuehrer());

        // Urlaubskontingent prüfen (nur für URLAUB-Typ bei normalen Mitarbeitern)
        if (!istGf && typ == Urlaubsantrag.Typ.URLAUB) {
            // Probe-Rechnung mit den beantragten Tagen: Tage bis zum Verfallstag dürfen den
            // Vorjahresrest nutzen, Tage danach nur den Anspruch (Datum „heute“ aus der Clock).
            List<LocalDate> beantragt = urlaubstage(mitarbeiterId, von, bis);
            UrlaubskontoService.Antragspruefung pruefung = urlaubskontoService.pruefeAntrag(mitarbeiter,
                    von.getYear(), beantragt);
            if (!pruefung.reicht()) {
                String grund = pruefung.vorjahresrestVerfaellt() && pruefung.verfallsdatum() != null
                        ? ". Resturlaub aus dem Vorjahr kann nur bis " + UrlaubsantragTexte.tag(pruefung.verfallsdatum())
                                + " genommen werden."
                        : "";
                throw new IllegalStateException(
                        String.format("Nicht genügend Urlaubstage. Verbleibend: %s, Beantragt: %s",
                                UrlaubstageRechner.formatTage(pruefung.verbleibendVorher()), UrlaubstageRechner.formatTage(pruefung.beantragteTage()))
                                + grund);
            }
        }

        if (istGf) {
            // Bucht gleich Kalendertage. Vor der Prüfung sperren, sonst kommt derselbe Antrag zweimal durch.
            antragSperre.sperreMitarbeiter(mitarbeiterId);
        }

        // Keine überschneidenden Anträge, außer: Im genehmigten Urlaub darf man sich krankmelden (§ 9 BUrlG).
        List<Urlaubsantrag> ueberlappend = repository.findOverlapping(mitarbeiterId, von, bis).stream()
                .filter(a -> typ != Urlaubsantrag.Typ.KRANKHEIT || a.getTyp() != Urlaubsantrag.Typ.URLAUB
                        || a.getStatus() != Urlaubsantrag.Status.GENEHMIGT)
                .toList();
        if (!ueberlappend.isEmpty()) {
            throw new IllegalStateException(UrlaubsantragTexte.schonBeantragt(ueberlappend.getFirst()));
        }

        Urlaubsantrag antrag = new Urlaubsantrag();
        antrag.setMitarbeiter(mitarbeiter);
        antrag.setVonDatum(von);
        antrag.setBisDatum(bis);
        antrag.setBemerkung(bemerkung);
        antrag.setTyp(typ != null ? typ : Urlaubsantrag.Typ.URLAUB);
        antrag.setStatus(istGf ? Urlaubsantrag.Status.GENEHMIGT : Urlaubsantrag.Status.OFFEN);

        Urlaubsantrag savedAntrag = repository.save(antrag);

        // Bei Geschäftsführern wird der Urlaub direkt genehmigt und Abwesenheiten mit 0 Stunden erfasst
        if (istGf) {
            // Ohne Urlaubskonto gibt es nichts zurückzugeben: Krankheit nur an Tagen ohne Urlaub.
            bucheTage(savedAntrag, urlaubBeiKrankheit.nochZuBuchen(savedAntrag, werktageRechner.werktageOhneFeiertage(von, bis), false),
                    Map.of(), " (GF-Eintrag)");
            invalidiereBetroffeneMonate(mitarbeiterId, von, bis);
        }

        return savedAntrag;
    }

    /**
     * Konvertiert Urlaubsantrag.Typ zu AbwesenheitsTyp.
     */
    private AbwesenheitsTyp toAbwesenheitsTyp(Urlaubsantrag.Typ typ) {
        return switch (typ) {
            case URLAUB -> AbwesenheitsTyp.URLAUB;
            case KRANKHEIT -> AbwesenheitsTyp.KRANKHEIT;
            case FORTBILDUNG -> AbwesenheitsTyp.FORTBILDUNG;
            case ZEITAUSGLEICH -> AbwesenheitsTyp.ZEITAUSGLEICH;
            default -> AbwesenheitsTyp.URLAUB; // Fallback für ARBEIT, PAUSE (sollte nicht vorkommen)
        };
    }

    /**
     * Trägt die Tage eines Antrags als Abwesenheit ein; Tage, die es mit dieser Art schon gibt, bleiben.
     * Krankheitstage während einer langen Krankheit zählen gleich zu deren Phase. Ohne Eintrag in
     * {@code stundenJeTag} werden 0 Stunden gebucht (Geschäftsführer).
     */
    private void bucheTage(Urlaubsantrag antrag, List<LocalDate> tage, Map<LocalDate, BigDecimal> stundenJeTag,
            String notizZusatz) {
        AbwesenheitsTyp typ = toAbwesenheitsTyp(antrag.getTyp());
        List<Abwesenheit> neue = new java.util.ArrayList<>();
        for (LocalDate tag : tage) {
            if (abwesenheitRepository.existsByMitarbeiterIdAndDatumAndTyp(antrag.getMitarbeiter().getId(), tag, typ)) {
                continue;
            }
            Abwesenheit abwesenheit = new Abwesenheit();
            abwesenheit.setMitarbeiter(antrag.getMitarbeiter());
            abwesenheit.setUrlaubsantrag(antrag);
            abwesenheit.setTyp(typ);
            abwesenheit.setDatum(tag);
            abwesenheit.setStunden(stundenJeTag.getOrDefault(tag, BigDecimal.ZERO));
            abwesenheit.setNotiz(antrag.getTyp().name() + notizZusatz);
            neue.add(abwesenheit);
        }
        krankheitstagZuordnung.ordneNeueZu(neue);
        neue.forEach(abwesenheitRepository::save);
    }

    /**
     * Genehmigt einen Urlaubsantrag und erstellt entsprechende
     * Abwesenheits-Einträge.
     *
     * Die Urlaubsstunden je Tag sind die Gegenbuchung zum Tagessoll (siehe
     * {@link TagesSollService}) und folgen deshalb während einer laufenden
     * Wiedereingliederung dem Stufenplan statt der vollen Sollstunden — sonst
     * entstünden Phantom-Überstunden. Das Urlaubs<b>kontingent</b> zählt
     * davon unberührt weiterhin volle Tage, nicht Stunden ({@link #getResturlaub}).
     *
     * @param urlaubZurueck nur bei Krankheit über genehmigtem Urlaub: {@code true} = Attest liegt vor, die Urlaubstage
     *                      werden Krankheitstage; {@code false} = Urlaub bleibt; {@code null} = nicht beantwortet
     * @throws UngueltigeEingabeException Urlaub liegt im Zeitraum, aber {@code urlaubZurueck} fehlt
     */
    @Transactional
    public Urlaubsantrag approveAntrag(Long antragId, Boolean urlaubZurueck) {
        Urlaubsantrag antrag = zumAendern(antragId);

        if (antrag.getStatus() != Urlaubsantrag.Status.OFFEN) {
            throw new IllegalStateException("Nur offene Anträge können genehmigt werden");
        }

        boolean istGf = Boolean.TRUE.equals(antrag.getMitarbeiter().getIstGeschaeftsfuehrer());

        // Geschäftsführer haben keine Arbeitszeit: Mo–Fr. Alle anderen: jeder Tag mit Soll,
        // also auch der Samstag, aber nicht der freie Mittwoch (Issue #270). Welche Tage Soll
        // haben, entscheidet unten die Soll-Map; hier fallen nur die Feiertage heraus.
        List<LocalDate> buchungstage = istGf
                ? werktageRechner.werktageOhneFeiertage(antrag.getVonDatum(), antrag.getBisDatum())
                : antrag.getVonDatum().datesUntil(antrag.getBisDatum().plusDays(1))
                        .filter(tag -> !feiertagService.istFeiertag(tag))
                        .toList();

        if (!istGf) {
            // Vertragsdaten einmal laden und alle Buchungstage vor der ersten Änderung prüfen.
            // Der heutige Kontoschalter darf historische Buchungen nicht verhindern. Ein
            // Wochenende ohne Arbeitszeit kostet ohnehin keinen Urlaub.
            List<ZeitkontoVersion> versionen = zeitkontoService.versionenImZeitraum(
                    antrag.getMitarbeiter().getId(), antrag.getVonDatum(), antrag.getBisDatum());
            for (LocalDate tag : buchungstage) {
                if (!hatArbeitszeit(versionen, tag) && WerktageRechner.istMontagBisFreitag(tag)) {
                    throw new IllegalStateException("Für den " + UrlaubsantragTexte.tag(tag)
                            + " ist noch keine Arbeitszeit hinterlegt. Bitte zuerst Arbeitszeit zuweisen.");
                }
            }
        }

        pruefeMonateNichtFestgeschrieben(antrag);

        // Soll-Stunden für den GESAMTEN Zeitraum auf einmal laden
        Map<LocalDate, BigDecimal> sollStundenJeTag = istGf
                ? Map.of()
                : tagesSollService.arbeitsSollJeTag(
                        antrag.getMitarbeiter().getId(), antrag.getVonDatum(), antrag.getBisDatum());

        List<LocalDate> tage = istGf ? buchungstage : buchungstage.stream()
                .filter(tag -> sollStundenJeTag.getOrDefault(tag, BigDecimal.ZERO).signum() > 0).toList();
        bucheTage(antrag, urlaubBeiKrankheit.nochZuBuchen(antrag, tage, urlaubZurueck), sollStundenJeTag, istGf ? " (GF-Eintrag)" : " (Antrag #" + antrag.getId() + ")");

        antrag.setStatus(Urlaubsantrag.Status.GENEHMIGT);
        markiereEntscheidung(antrag);

        // MonatsSaldo-Cache invalidieren für alle betroffenen Monate
        invalidiereBetroffeneMonate(antrag.getMitarbeiter().getId(),
                antrag.getVonDatum(), antrag.getBisDatum());

        Urlaubsantrag gespeichert = repository.save(antrag);
        push.entschieden(antrag, "genehmigt");
        return gespeichert;
    }

    /**
     * Lehnt einen Urlaubsantrag ab.
     */
    @Transactional
    public Urlaubsantrag rejectAntrag(Long antragId) {
        Urlaubsantrag antrag = zumAendern(antragId);

        if (antrag.getStatus() != Urlaubsantrag.Status.OFFEN) {
            throw new IllegalStateException("Nur offene Anträge können abgelehnt werden");
        }
        antrag.setStatus(Urlaubsantrag.Status.ABGELEHNT);
        markiereEntscheidung(antrag);
        Urlaubsantrag gespeichert = repository.save(antrag);
        push.entschieden(antrag, "abgelehnt");
        return gespeichert;
    }

    /**
     * Storniert einen Urlaubsantrag (Büro, PC): offene und genehmigte Anträge.
     * Zugehörige Abwesenheiten werden gelöscht, der Resturlaub steigt wieder.
     *
     * @throws IllegalStateException   bereits storniert oder abgelehnt
     * @throws ResponseStatusException 409, wenn ein betroffener Monat festgeschrieben ist
     */
    @Transactional
    public Urlaubsantrag stornoAntrag(Long antragId) {
        Urlaubsantrag antrag = zumAendern(antragId);
        Urlaubsantrag gespeichert = storniere(antrag);
        markiereEntscheidung(antrag);
        push.entschieden(antrag, "vom Büro storniert");
        return gespeichert;
    }

    /**
     * Zurückziehen über ältere Stände der Handy-App: nur der eigene Antrag und nur,
     * solange er offen ist. PC und neue App nutzen den {@link UrlaubsrueckzugService}.
     *
     * @throws ResponseStatusException 403 bei fremdem Antrag
     * @throws IllegalStateException   wenn der Antrag nicht mehr offen ist
     */
    @Transactional
    public Urlaubsantrag ziehEigenenAntragZurueck(Long antragId, Long mitarbeiterId) {
        Urlaubsantrag antrag = eigenerAntrag(antragId, mitarbeiterId);
        if (antrag.getStatus() == Urlaubsantrag.Status.GENEHMIGT) {
            throw new IllegalStateException("Genehmigten Urlaub nimmt das Büro zurück. Bitte dort melden.");
        }
        return storniere(antrag);
    }

    private Urlaubsantrag zumAendern(Long antragId) {
        return antragSperre.zumAendern(antragId).orElseThrow(() -> new IllegalArgumentException("Antrag nicht gefunden"));
    }

    private Urlaubsantrag eigenerAntrag(Long antragId, Long mitarbeiterId) {
        Urlaubsantrag antrag = zumAendern(antragId);
        if (mitarbeiterId == null || !mitarbeiterId.equals(antrag.getMitarbeiter().getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Zugriff verweigert.");
        }
        return antrag;
    }

    private void pruefeStornierbar(Urlaubsantrag antrag) {
        if (antrag.getStatus() == Urlaubsantrag.Status.STORNIERT) {
            throw new IllegalStateException("Dieser Antrag ist bereits storniert.");
        }
        if (antrag.getStatus() == Urlaubsantrag.Status.ABGELEHNT) {
            throw new IllegalStateException("Ein abgelehnter Antrag kann nicht storniert werden.");
        }
    }

    /**
     * Der eine Weg ins Storno, für Büro und {@link UrlaubsrueckzugService}: Kalendertage weg, Saldo neu, laufende
     * Anfrage zum Zurückziehen erledigt. Der Antrag kommt über {@link AntragSperre#zumAendern}. Wer entschieden hat und wer es erfährt, regelt der Aufrufer.
     */
    @Transactional
    public Urlaubsantrag storniere(Urlaubsantrag antrag) {
        pruefeStornierbar(antrag);
        if (antrag.getStatus() == Urlaubsantrag.Status.GENEHMIGT) {
            // Nur genehmigte Anträge haben Tage im Kalender, die in einem
            // abgeschlossenen Monat liegen könnten.
            pruefeMonateNichtFestgeschrieben(antrag);
        }

        krankheitstageEintragen.nachStorno(antrag);

        // MonatsSaldo-Cache invalidieren für alle betroffenen Monate
        invalidiereBetroffeneMonate(antrag.getMitarbeiter().getId(),
                antrag.getVonDatum(), antrag.getBisDatum());

        antrag.setStatus(Urlaubsantrag.Status.STORNIERT);
        antrag.setRueckzugBeantragtAm(null);
        antrag.setRueckzugErgebnis(null);
        return repository.save(antrag);
    }

    /**
     * Invalidiert MonatsSaldo-Cache für alle Monate in einem Datumsbereich.
     */
    private void invalidiereBetroffeneMonate(Long mitarbeiterId, LocalDate von, LocalDate bis) {
        java.time.YearMonth start = java.time.YearMonth.from(von);
        java.time.YearMonth end = java.time.YearMonth.from(bis);
        for (java.time.YearMonth ym = start; !ym.isAfter(end); ym = ym.plusMonths(1)) {
            monatsSaldoService.invalidiereMonat(mitarbeiterId, ym.getYear(), ym.getMonthValue());
        }
    }

    /**
     * Genehmigen oder Stornieren schreibt Abwesenheiten in die betroffenen
     * Monate – das darf in einem festgeschriebenen Monat nicht still passieren.
     */
    private void pruefeMonateNichtFestgeschrieben(Urlaubsantrag antrag) {
        Long mitarbeiterId = antrag.getMitarbeiter().getId();
        YearMonth start = YearMonth.from(antrag.getVonDatum());
        YearMonth end = YearMonth.from(antrag.getBisDatum());
        for (YearMonth ym = start; !ym.isAfter(end); ym = ym.plusMonths(1)) {
            if (monatsSaldoService.isMonatFestgeschrieben(mitarbeiterId, ym.getYear(), ym.getMonthValue())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, String.format(
                        "Der Monat %02d/%d ist bereits festgeschrieben. Bitte zuerst den Monatsabschluss zurücksetzen.",
                        ym.getMonthValue(), ym.getYear()));
            }
        }
    }

    /** Auch für die Entscheidung über das Zurückziehen ({@link UrlaubsrueckzugService}). */
    static void markiereEntscheidung(Urlaubsantrag antrag) {
        antrag.setEntschiedenAm(LocalDateTime.now());
        antrag.setEntscheidungGesehen(false);
    }

    /** Entschiedene Anträge, die der Mitarbeiter noch nicht mit „Verstanden" bestätigt hat. */
    @Transactional(readOnly = true)
    public List<UrlaubsentscheidungDto> neueEntscheidungen(Long mitarbeiterId) {
        return repository.findUngeseheneEntscheidungen(mitarbeiterId,
                EnumSet.of(Urlaubsantrag.Status.GENEHMIGT, Urlaubsantrag.Status.ABGELEHNT,
                        Urlaubsantrag.Status.STORNIERT))
                .stream()
                .map(UrlaubsentscheidungDto::from)
                .toList();
    }

    /**
     * Eine einzelne Entscheidung als gelesen markieren – Handy: nur der eigene Antrag.
     *
     * @throws IllegalArgumentException unbekannter Antrag
     * @throws ResponseStatusException  403 bei fremdem Antrag oder fehlendem Mitarbeiter
     */
    @Transactional
    public void eigeneEntscheidungGesehen(Long antragId, Long mitarbeiterId) {
        Urlaubsantrag antrag = eigenerAntrag(antragId, mitarbeiterId);
        markiereGesehen(antrag);
    }

    /** Büro-Anmeldung (PC): jede Entscheidung darf als gelesen markiert werden. */
    @Transactional
    public void entscheidungGesehenImBuero(Long antragId) {
        markiereGesehen(zumAendern(antragId));
    }

    private void markiereGesehen(Urlaubsantrag antrag) {
        if (!antrag.isEntscheidungGesehen()) {
            antrag.setEntscheidungGesehen(true);
            repository.save(antrag);
        }
    }

    /** Anträge aller Mitarbeiter mit diesem Stand, für die Admins: offene mit dem frühesten Beginn zuerst, sonst der späteste. */
    public Seite<AntragDto> antraege(Urlaubsantrag.Status status, int seite, int groesse) {
        Sort beginn = Sort.by("vonDatum");
        Sort sortierung = (status == Urlaubsantrag.Status.OFFEN ? beginn : beginn.descending()).and(Sort.by("id"));
        Page<Urlaubsantrag> gefunden = repository.findByStatus(status,
                SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, sortierung));
        Map<Long, Integer> urlaubstage = urlaubBeiKrankheit.urlaubstageJeAntrag(gefunden.getContent());
        return Seite.aus(gefunden, a -> AntragDto.von(a, urlaubstage.getOrDefault(a.getId(), 0)));
    }

    public List<Urlaubsantrag> getAntraegeByMitarbeiter(Long mitarbeiterId) {
        return repository.findByMitarbeiterIdOrderByVonDatumDesc(mitarbeiterId);
    }

    /**
     * Gibt Anträge eines Mitarbeiters für ein bestimmtes Jahr zurück.
     */
    public List<Urlaubsantrag> getAntraegeByMitarbeiterAndYear(Long mitarbeiterId, int jahr) {
        LocalDate start = LocalDate.of(jahr, 1, 1);
        LocalDate end = LocalDate.of(jahr, 12, 31);
        return repository.findByMitarbeiterIdAndVonDatumBetweenOrderByVonDatumDesc(mitarbeiterId, start, end);
    }

    /**
     * Gibt Anträge eines Mitarbeiters mit einem bestimmten Status zurück.
     */
    public List<Urlaubsantrag> getAntraegeByMitarbeiterAndStatus(Long mitarbeiterId, Urlaubsantrag.Status status) {
        return repository.findByMitarbeiterIdAndStatusOrderByVonDatumDesc(mitarbeiterId, status);
    }

    /**
     * Verbleibende Urlaubstage eines Mitarbeiters für ein Jahr (heutiger Stand,
     * inklusive Resturlaub aus dem Vorjahr). Rechnung: {@link UrlaubskontoService}.
     */
    @Transactional(readOnly = true)
    public BigDecimal getResturlaub(Long mitarbeiterId, int jahr) {
        return getUrlaubskonto(mitarbeiterId, jahr).verbleibend();
    }

    /** Das ganze Urlaubskonto eines Jahres – mit Übertrag und Verfall für die Anzeige. */
    @Transactional(readOnly = true)
    public Urlaubskonto getUrlaubskonto(Long mitarbeiterId, int jahr) {
        return getUrlaubskonto(mitarbeiterId, jahr, null);
    }

    /**
     * Urlaubskonto zu einem Stichtag (z. B. erster Tag eines Antrags): Liegt er nach
     * dem Verfallstag, ist der Vorjahresrest schon weg. {@code null} = heutiger Stand.
     */
    @Transactional(readOnly = true)
    public Urlaubskonto getUrlaubskonto(Long mitarbeiterId, int jahr, LocalDate stichtag) {
        Mitarbeiter mitarbeiter = mitarbeiterRepository.findById(mitarbeiterId)
                .orElseThrow(() -> new IllegalArgumentException("Mitarbeiter nicht gefunden"));
        return stichtag == null
                ? urlaubskontoService.berechne(mitarbeiter, jahr)
                : urlaubskontoService.berechne(mitarbeiter, jahr, stichtag);
    }

    /**
     * Prüft, ob der angefragte Urlaubszeitraum in eine laufende Krankmeldung
     * fällt, und liefert dazu Hinweistexte fürs Büro. Das ist eine Warnung,
     * keine Sperre — der Antrag wird dadurch nicht blockiert, das Büro
     * entscheidet.
     */
    @Transactional(readOnly = true)
    public List<String> pruefeHinweise(Long mitarbeiterId, LocalDate von, LocalDate bis) {
        return langzeitkrankmeldungService.pruefeUrlaubsHinweise(mitarbeiterId, von, bis);
    }

    /**
     * Was kostet ein Urlaub von … bis an Urlaubstagen, und reicht der Resturlaub?
     * Rechnet wie {@link #createAntrag}: Feiertage und Tage ohne Soll zählen nicht,
     * schon gebuchter Urlaub nicht doppelt. Für die Schätzung in der Handy-App.
     */
    @Transactional(readOnly = true)
    public UrlaubsVorschau vorschau(Long mitarbeiterId, LocalDate von, LocalDate bis) {
        pruefeZeitraum(von, bis);
        Mitarbeiter mitarbeiter = mitarbeiterRepository.findById(mitarbeiterId)
                .orElseThrow(() -> new IllegalArgumentException("Mitarbeiter nicht gefunden"));
        if (Boolean.TRUE.equals(mitarbeiter.getIstGeschaeftsfuehrer())) {
            return new UrlaubsVorschau(BigDecimal.valueOf(werktageRechner.werktageOhneFeiertage(von, bis).size()), null, true);
        }
        UrlaubskontoService.Antragspruefung pruefung = urlaubskontoService.pruefeAntrag(mitarbeiter,
                von.getYear(), urlaubstage(mitarbeiterId, von, bis));
        return new UrlaubsVorschau(pruefung.beantragteTage(), pruefung.verbleibendVorher(), pruefung.reicht());
    }

    private static void pruefeZeitraum(LocalDate von, LocalDate bis) {
        if (von == null || bis == null) {
            throw new UngueltigeEingabeException("Bitte Beginn und Ende angeben.");
        }
        if (bis.isBefore(von)) {
            throw new UngueltigeEingabeException("Das Ende darf nicht vor dem Beginn liegen.");
        }
        if (von.plusYears(1).isBefore(bis)) {
            throw new UngueltigeEingabeException("Ein Antrag darf höchstens ein Jahr umfassen.");
        }
    }

    /** Ergebnis von {@link #vorschau}; {@code verbleibend} ist null bei Geschäftsführern (kein Kontingent). */
    public record UrlaubsVorschau(BigDecimal arbeitstage, BigDecimal verbleibend, boolean reicht) {
    }

    /**
     * Tage, die Urlaub kosten: ohne Feiertage und nur, wo der Mitarbeiter laut Arbeitszeit
     * Sollstunden hat (auch Samstag). Für Tage ohne hinterlegte Arbeitszeit gilt Mo–Fr; die
     * Genehmigung lehnt solche Tage ohnehin mit „keine Arbeitszeit hinterlegt“ ab.
     */
    private List<LocalDate> urlaubstage(Long mitarbeiterId, LocalDate von, LocalDate bis) {
        List<ZeitkontoVersion> versionen = zeitkontoService.versionenImZeitraum(mitarbeiterId, von, bis);
        Map<LocalDate, BigDecimal> soll = versionen.isEmpty()
                ? Map.of()
                : tagesSollService.arbeitsSollJeTag(mitarbeiterId, von, bis);
        // Feiertage einmal für den ganzen Zeitraum laden statt zwei Abfragen je Tag.
        java.util.Set<LocalDate> feiertage = feiertagService.getFeiertageZwischen(von, bis).stream()
                .map(Feiertag::getDatum)
                .collect(java.util.stream.Collectors.toSet());
        List<LocalDate> tage = new java.util.ArrayList<>();
        for (LocalDate d = von; !d.isAfter(bis); d = d.plusDays(1)) {
            LocalDate tag = d;
            boolean kostetUrlaub = hatArbeitszeit(versionen, tag)
                    ? soll.getOrDefault(tag, BigDecimal.ZERO).signum() > 0
                    : WerktageRechner.istMontagBisFreitag(tag);
            if (kostetUrlaub && !feiertage.contains(tag)) {
                tage.add(tag);
            }
        }
        return tage;
    }

    private static boolean hatArbeitszeit(List<ZeitkontoVersion> versionen, LocalDate tag) {
        return versionen.stream().anyMatch(v -> !v.getGueltigVon().isAfter(tag)
                && (v.getGueltigBis() == null || !v.getGueltigBis().isBefore(tag)));
    }

}
