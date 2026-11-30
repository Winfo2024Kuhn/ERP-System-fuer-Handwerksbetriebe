package org.example.kalkulationsprogramm.service.verrechnungslohn;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Arbeitsgang;
import org.example.kalkulationsprogramm.domain.ArbeitsgangStundensatz;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.SatzVergleich;
import org.example.kalkulationsprogramm.repository.ArbeitsgangRepository;
import org.example.kalkulationsprogramm.repository.ArbeitsgangStundensatzRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Stundensätze der Arbeitsgänge eines Jahres gegen den Vorschlag des Rechners (Fachregel 13,
 * docs/stundensatz-rechner-api.md): vergleichen (nur Anzeige) und übernehmen, auf Wunsch nur
 * Erhöhungen. Vorschlag = Verkaufspreis je Stunde + Aufschlag der Abteilung, auf Cent gerundet.
 * Verglichen wird mit dem Satz, der für das Jahr gilt ({@link GeltenderSatz}). Arbeitsgänge und ihre
 * Sätze sind kurze Stammdatenlisten und kommen je in einer Abfrage.
 */
@Component
@RequiredArgsConstructor
public class ArbeitsgangSaetze {

    private static final BigDecimal HUNDERT = BigDecimal.valueOf(100);

    private final ArbeitsgangRepository arbeitsgangRepository;
    private final ArbeitsgangStundensatzRepository stundensatzRepository;

    /** Sortiert: zu niedrige zuerst (ohne Satz vorn, dann größte Differenz), dann Bezeichnung. */
    public List<SatzVergleich> vergleiche(int jahr, BigDecimal verkaufspreis, Map<Long, BigDecimal> aufschlaege) {
        if (verkaufspreis == null || verkaufspreis.signum() <= 0) {
            return List.of();
        }
        Map<Long, List<ArbeitsgangStundensatz>> saetze = alleSaetze();
        return arbeitsgangRepository.findAll().stream()
                .map(ag -> zeile(ag, GeltenderSatz.fuer(saetze.getOrDefault(ag.getId(), List.of()), jahr),
                        vorschlag(ag, verkaufspreis, aufschlaege)))
                .sorted(REIHENFOLGE)
                .toList();
    }

    /**
     * Schreibt den Vorschlag als Satz für {@code jahr} auf die Arbeitsgänge (vorhandener Satz des
     * Jahres wird überschrieben, sonst neu angelegt).
     *
     * @param nurErhoehen nur, wenn der geltende Satz fehlt oder unter dem Vorschlag liegt
     * @return Anzahl geschriebener Sätze
     */
    public int uebernimm(int jahr, BigDecimal verkaufspreis, Map<Long, BigDecimal> aufschlaege, boolean nurErhoehen) {
        Map<Long, List<ArbeitsgangStundensatz>> saetze = alleSaetze();
        int aktualisiert = 0;
        for (Arbeitsgang ag : arbeitsgangRepository.findAll()) {
            BigDecimal agSatz = vorschlag(ag, verkaufspreis, aufschlaege);
            GeltenderSatz geltend = GeltenderSatz.fuer(saetze.getOrDefault(ag.getId(), List.of()), jahr);
            if (nurErhoehen && geltend.satz() != null && geltend.satz().compareTo(agSatz) >= 0) {
                continue;
            }
            if (agSatz.signum() <= 0) {
                // Ein zu großer Abschlag darf keinen Null- oder negativen Satz schreiben;
                // @Transactional des Aufrufers rollt bereits geschriebene Sätze zurück.
                String abteilung = ag.getAbteilung() != null ? ag.getAbteilung().getName() : "ohne Abteilung";
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Der Abschlag für die Abteilung \""
                        + abteilung + "\" ist zu groß und würde einen Stundensatz von " + agSatz
                        + " € ergeben. Bitte den Abschlag verringern.");
            }
            ArbeitsgangStundensatz eintrag = geltend.eintragDesJahres() != null
                    ? geltend.eintragDesJahres() : new ArbeitsgangStundensatz();
            eintrag.setArbeitsgang(ag);
            eintrag.setJahr(jahr);
            eintrag.setSatz(agSatz);
            stundensatzRepository.save(eintrag);
            aktualisiert++;
        }
        return aktualisiert;
    }

    /** Alle Sätze, einmal geladen und nach Arbeitsgang gruppiert (wenige je Arbeitsgang und Jahr). */
    private Map<Long, List<ArbeitsgangStundensatz>> alleSaetze() {
        Map<Long, List<ArbeitsgangStundensatz>> nachArbeitsgang = new HashMap<>();
        for (ArbeitsgangStundensatz s : stundensatzRepository.findAll()) {
            if (s.getArbeitsgang() != null && s.getSatz() != null) {
                nachArbeitsgang.computeIfAbsent(s.getArbeitsgang().getId(), id -> new ArrayList<>()).add(s);
            }
        }
        return nachArbeitsgang;
    }

    private static BigDecimal vorschlag(Arbeitsgang ag, BigDecimal verkaufspreis, Map<Long, BigDecimal> aufschlaege) {
        BigDecimal aufschlag = ag.getAbteilung() != null && ag.getAbteilung().getId() != null
                ? aufschlaege.getOrDefault(ag.getAbteilung().getId(), BigDecimal.ZERO)
                : BigDecimal.ZERO;
        return verkaufspreis.add(aufschlag).setScale(2, RoundingMode.HALF_UP);
    }

    private static SatzVergleich zeile(Arbeitsgang ag, GeltenderSatz geltend, BigDecimal vorschlag) {
        SatzVergleich v = new SatzVergleich();
        v.setArbeitsgangId(ag.getId());
        v.setBezeichnung(ag.getBeschreibung());
        if (ag.getAbteilung() != null) {
            v.setAbteilungId(ag.getAbteilung().getId());
            v.setAbteilungName(ag.getAbteilung().getName());
        }
        v.setVorschlag(vorschlag);
        BigDecimal satz = geltend.satz();
        v.setAktuellerSatz(satz);
        v.setSatzAusJahr(geltend.ausJahr());
        if (satz == null) {
            v.setZuNiedrig(true);
            return v;
        }
        BigDecimal differenz = vorschlag.subtract(satz);
        v.setDifferenzEuro(differenz);
        if (satz.signum() != 0) {
            v.setDifferenzProzent(differenz.multiply(HUNDERT).divide(satz, 1, RoundingMode.HALF_UP));
        }
        v.setZuNiedrig(satz.compareTo(vorschlag) < 0);
        return v;
    }

    private static final Comparator<SatzVergleich> REIHENFOLGE = Comparator
            .comparing((SatzVergleich v) -> !v.isZuNiedrig())
            .thenComparing(SatzVergleich::getDifferenzEuro, Comparator.nullsFirst(Comparator.reverseOrder()))
            .thenComparing(v -> v.getBezeichnung() == null ? "" : v.getBezeichnung(), String.CASE_INSENSITIVE_ORDER);
}
