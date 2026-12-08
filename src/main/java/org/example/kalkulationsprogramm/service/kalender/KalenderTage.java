package org.example.kalkulationsprogramm.service.kalender;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.Feiertag;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.example.kalkulationsprogramm.service.TagesSollService;
import org.example.kalkulationsprogramm.service.zeitbuchung.ZeitbuchungAnzeige;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * Die Tageszeilen des Zeitkalenders eines Mitarbeiters für einen Monat (Issue #451, vorher im
 * {@code ZeitverwaltungController}): je Tag Feiertag, Soll, Feiertagsgutschrift, Buchungen samt
 * Abwesenheiten als virtuelle Einträge und das Tages-Ist.
 *
 * <p>Tages-Ist = Feiertagsgutschrift ({@link TagesSollService#feiertagsGutschriftJeTag}, am halben
 * Feiertag die halbe Stundenzahl) + Abwesenheiten mit Ist-Gutschrift
 * ({@link org.example.kalkulationsprogramm.domain.AbwesenheitsTyp#zaehltInsIst()}: Zeitausgleich
 * zählt nicht, wie im MonatsSaldo) + abgeschlossene Arbeitsbuchungen (Minuten / 60, je Buchung auf
 * zwei Stellen gerundet; Pausen zählen nicht). Soll und Gutschrift werden einmal für den ganzen
 * Monat geladen, nicht je Tag. Die Monatssummen kommen nicht von hier, sondern aus dem MonatsSaldo
 * (siehe {@code ZeitKalenderController}).</p>
 */
@Service
@RequiredArgsConstructor
public class KalenderTage {

    private static final BigDecimal SECHZIG = new BigDecimal("60");

    private final FeiertagService feiertagService;
    private final ZeitbuchungRepository zeitbuchungRepository;
    private final AbwesenheitRepository abwesenheitRepository;
    private final TagesSollService tagesSollService;

    /**
     * @param tage      eine Zeile je Kalendertag (Felder siehe {@code docs/API_REFERENZ.md}, Kalender)
     * @param feiertage aktive Feiertage im Monat
     */
    public record Monat(List<Map<String, Object>> tage, List<Feiertag> feiertage) {
    }

    public Monat fuer(Long mitarbeiterId, YearMonth monat) {
        LocalDate ersterTag = monat.atDay(1);
        LocalDate letzterTag = monat.atEndOfMonth();

        List<Feiertag> feiertage = feiertagService.getFeiertageZwischen(ersterTag, letzterTag);
        List<Zeitbuchung> buchungen = zeitbuchungRepository
                .findByMitarbeiterIdAndStartZeitAfter(mitarbeiterId, ersterTag.atStartOfDay());
        List<Abwesenheit> abwesenheiten = abwesenheitRepository
                .findByMitarbeiterIdAndDatumBetween(mitarbeiterId, ersterTag, letzterTag);

        Map<LocalDate, List<Map<String, Object>>> eintraegeJeTag = buchungenJeTag(buchungen, ersterTag, letzterTag);
        for (Abwesenheit a : abwesenheiten) {
            eintraegeJeTag.computeIfAbsent(a.getDatum(), k -> new ArrayList<>()).add(alsEintrag(a));
        }
        Map<LocalDate, BigDecimal> abwesenheitsGutschriftJeTag = abwesenheitsGutschriftJeTag(abwesenheiten);
        Map<LocalDate, BigDecimal> sollJeTag = tagesSollService.arbeitsSollJeTag(mitarbeiterId, ersterTag, letzterTag);
        Map<LocalDate, BigDecimal> feiertagsGutschriftJeTag =
                tagesSollService.feiertagsGutschriftJeTag(mitarbeiterId, ersterTag, letzterTag);

        List<Map<String, Object>> tage = new ArrayList<>();
        for (LocalDate tag = ersterTag; !tag.isAfter(letzterTag); tag = tag.plusDays(1)) {
            List<Map<String, Object>> eintraege = eintraegeJeTag.getOrDefault(tag, Collections.emptyList());
            Feiertag feiertag = feiertagAm(feiertage, tag);
            Map<String, Object> zeile = new LinkedHashMap<>();
            zeile.put("datum", tag.toString());
            zeile.put("wochentag", tag.getDayOfWeek().getValue());
            zeile.put("istFeiertag", feiertag != null);
            zeile.put("feiertagName", feiertag != null ? feiertag.getBezeichnung() : null);
            zeile.put("sollStunden", sollJeTag.get(tag));
            zeile.put("feiertagsStunden", feiertagsGutschriftJeTag.get(tag));
            zeile.put("buchungen", eintraege);
            zeile.put("istStunden", feiertagsGutschriftJeTag.get(tag)
                    .add(abwesenheitsGutschriftJeTag.getOrDefault(tag, BigDecimal.ZERO))
                    .add(gearbeitetAusEintraegen(eintraege)));
            tage.add(zeile);
        }
        return new Monat(tage, feiertage);
    }

    private static Map<LocalDate, List<Map<String, Object>>> buchungenJeTag(List<Zeitbuchung> buchungen,
            LocalDate ersterTag, LocalDate letzterTag) {
        Map<LocalDate, List<Map<String, Object>>> jeTag = new HashMap<>();
        for (Zeitbuchung b : buchungen) {
            if (b.getStartZeit() == null) {
                continue;
            }
            LocalDate tag = b.getStartZeit().toLocalDate();
            if (!tag.isBefore(ersterTag) && !tag.isAfter(letzterTag)) {
                jeTag.computeIfAbsent(tag, k -> new ArrayList<>()).add(ZeitbuchungAnzeige.alsMap(b));
            }
        }
        return jeTag;
    }

    private static Map<LocalDate, BigDecimal> abwesenheitsGutschriftJeTag(List<Abwesenheit> abwesenheiten) {
        Map<LocalDate, BigDecimal> jeTag = new HashMap<>();
        for (Abwesenheit a : abwesenheiten) {
            if (a.getTyp() != null && a.getTyp().zaehltInsIst() && a.getStunden() != null) {
                jeTag.merge(a.getDatum(), a.getStunden(), BigDecimal::add);
            }
        }
        return jeTag;
    }

    /** Abwesenheit als virtueller Kalender-Eintrag; negative ID trennt sie von echten Buchungen. */
    private static Map<String, Object> alsEintrag(Abwesenheit a) {
        Map<String, Object> eintrag = new LinkedHashMap<>();
        eintrag.put("id", -a.getId());
        eintrag.put("abwesenheitId", a.getId()); // echte ID zum Löschen über /api/abwesenheit
        eintrag.put("projektId", null);
        eintrag.put("projektName", a.getTyp().name());
        eintrag.put("arbeitsgangId", null);
        eintrag.put("arbeitsgangName", "");
        eintrag.put("startZeit", "08:00:00");
        eintrag.put("endeZeit", null);
        eintrag.put("dauerMinuten", a.getStunden() != null ? a.getStunden().multiply(SECHZIG).longValue() : null);
        eintrag.put("dauerFormatiert", a.getStunden() != null ? a.getStunden() + "h" : null);
        eintrag.put("notiz", a.getNotiz());
        eintrag.put("typ", a.getTyp().name());
        return eintrag;
    }

    /** Arbeitsbuchungen des Tages; Pausen und virtuelle Abwesenheits-Einträge zählen nicht. */
    private static BigDecimal gearbeitetAusEintraegen(List<Map<String, Object>> eintraege) {
        BigDecimal summe = BigDecimal.ZERO;
        for (Map<String, Object> eintrag : eintraege) {
            Object typ = eintrag.get("typ");
            if (eintrag.containsKey("abwesenheitId") || (typ != null && "PAUSE".equals(typ.toString()))) {
                continue;
            }
            if (eintrag.get("dauerMinuten") != null) {
                summe = summe.add(new BigDecimal((Long) eintrag.get("dauerMinuten"))
                        .divide(SECHZIG, 2, RoundingMode.HALF_UP));
            }
        }
        return summe;
    }

    private static Feiertag feiertagAm(List<Feiertag> feiertage, LocalDate tag) {
        return feiertage.stream().filter(f -> f.getDatum().equals(tag)).findFirst().orElse(null);
    }
}
