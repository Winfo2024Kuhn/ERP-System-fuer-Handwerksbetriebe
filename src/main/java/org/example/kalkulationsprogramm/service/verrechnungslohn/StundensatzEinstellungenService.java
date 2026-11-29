package org.example.kalkulationsprogramm.service.verrechnungslohn;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.StundensatzAbteilungAufschlag;
import org.example.kalkulationsprogramm.domain.StundensatzGemeinkostenEigen;
import org.example.kalkulationsprogramm.domain.StundensatzKalkulation;
import org.example.kalkulationsprogramm.domain.StundensatzZusatzkosten;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.StundensatzEinstellungenRequest;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.StundensatzEinstellungenRequest.AbteilungAufschlag;
import org.example.kalkulationsprogramm.repository.AbteilungRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.StundensatzAbteilungAufschlagRepository;
import org.example.kalkulationsprogramm.repository.StundensatzGemeinkostenEigenRepository;
import org.example.kalkulationsprogramm.repository.StundensatzKalkulationRepository;
import org.example.kalkulationsprogramm.repository.StundensatzZusatzkostenRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Speichert die Stellschrauben des Stundensatz-Rechners je Jahr: Anteil interner Stunden,
 * Gewinn, Wagnis, Abteilungs-Aufschläge und eigene Beträge einzelner Kostenzeilen. Ohne
 * gespeicherte Werte gelten die Standards (5 % intern, 20 % Gewinn, 0 % Wagnis).
 */
@Service
@RequiredArgsConstructor
public class StundensatzEinstellungenService {

    static final int INTERNE_QUOTE_STANDARD = 5;
    static final BigDecimal GEWINN_STANDARD = new BigDecimal("20.00");
    static final BigDecimal WAGNIS_STANDARD = new BigDecimal("0.00");
    private static final BigDecimal HUNDERT = BigDecimal.valueOf(100);
    private static final BigDecimal FUENFZIG = BigDecimal.valueOf(50);
    private static final BigDecimal TAUSEND = BigDecimal.valueOf(1000);
    private static final BigDecimal BETRAG_MAX = new BigDecimal("10000000");
    private static final int SCHLUESSEL_MAX = 60;

    private final StundensatzKalkulationRepository kalkulationen;
    private final StundensatzAbteilungAufschlagRepository aufschlaege;
    private final StundensatzGemeinkostenEigenRepository eigene;
    private final StundensatzZusatzkostenRepository zusatzkosten;
    private final AbteilungRepository abteilungen;
    private final KostenstelleRepository kostenstellen;

    /**
     * Gespeicherter (oder Standard-)Stand eines Jahres.
     *
     * @param aufschlaege    Abteilung-ID → Euro je Stunde
     * @param eigeneBetraege Schlüssel der Kostenzeile → eigener Jahresbetrag
     */
    public record Stand(int interneQuoteProzent, BigDecimal gewinnProzent, BigDecimal wagnisProzent, boolean gespeichert,
                        Map<Long, BigDecimal> aufschlaege, Map<String, BigDecimal> eigeneBetraege,
                        List<StundensatzZusatzkosten> zusatzkosten) {
    }

    @Transactional(readOnly = true)
    public Stand lade(int jahr) {
        Map<Long, BigDecimal> proAbteilung = new HashMap<>();
        for (StundensatzAbteilungAufschlag a : aufschlaege.findByJahr(jahr)) {
            proAbteilung.put(a.getAbteilung().getId(), a.getAufschlagEuro());
        }
        Map<String, BigDecimal> eigen = new LinkedHashMap<>();
        for (StundensatzGemeinkostenEigen e : eigene.findByJahr(jahr)) {
            eigen.put(e.getSchluessel(), e.getBetragJahr());
        }
        List<StundensatzZusatzkosten> zusatz = zusatzkosten.findByJahrSortiert(jahr);
        return kalkulationen.findById(jahr)
                .map(k -> new Stand(k.getInterneQuoteProzent(), k.getGewinnProzent(), k.getWagnisProzent(), true,
                        proAbteilung, eigen, zusatz))
                .orElseGet(() -> new Stand(INTERNE_QUOTE_STANDARD, GEWINN_STANDARD, WAGNIS_STANDARD, false,
                        proAbteilung, eigen, zusatz));
    }

    /** Alle Abteilungen (kleine Stammdatentabelle) für die Aufschlag-Zeilen. */
    @Transactional(readOnly = true)
    public List<Abteilung> abteilungen() {
        return abteilungen.findAll();
    }

    /** Prüft alles, dann speichert es die Werte und ersetzt die Aufschläge des Jahres. */
    @Transactional
    public void speichere(int jahr, StundensatzEinstellungenRequest req) {
        if (req == null || req.interneQuoteProzent() == null || req.interneQuoteProzent() < 0
                || req.interneQuoteProzent() > 100) {
            throw ungueltig("Interne Stunden müssen zwischen 0 und 100 % liegen.");
        }
        if (!zwischen(req.gewinnProzent(), BigDecimal.ZERO, HUNDERT)) {
            throw ungueltig("Der Gewinn-Aufschlag muss zwischen 0 und 100 % liegen.");
        }
        if (!zwischen(req.wagnisProzent(), BigDecimal.ZERO, FUENFZIG)) {
            throw ungueltig("Das Wagnis muss zwischen 0 und 50 % liegen.");
        }
        Map<Long, StundensatzAbteilungAufschlag> neu = new LinkedHashMap<>();
        for (AbteilungAufschlag a : req.abteilungAufschlaege() == null ? List.<AbteilungAufschlag>of()
                : req.abteilungAufschlaege()) {
            Abteilung abteilung = a == null || a.abteilungId() == null ? null
                    : abteilungen.findById(a.abteilungId()).orElse(null);
            if (abteilung == null) {
                throw ungueltig("Diese Abteilung gibt es nicht mehr.");
            }
            if (!zwischen(a.aufschlagEuro(), TAUSEND.negate(), TAUSEND)) {
                throw ungueltig("Der Aufschlag muss zwischen -1.000 und 1.000 € liegen.");
            }
            StundensatzAbteilungAufschlag eintrag = new StundensatzAbteilungAufschlag();
            eintrag.setJahr(jahr);
            eintrag.setAbteilung(abteilung);
            eintrag.setAufschlagEuro(a.aufschlagEuro().setScale(2, RoundingMode.HALF_UP));
            neu.put(abteilung.getId(), eintrag);
        }
        StundensatzKalkulation k = kalkulationen.findById(jahr).orElseGet(StundensatzKalkulation::new);
        k.setJahr(jahr);
        k.setInterneQuoteProzent(req.interneQuoteProzent());
        k.setGewinnProzent(req.gewinnProzent().setScale(2, RoundingMode.HALF_UP));
        k.setWagnisProzent(req.wagnisProzent().setScale(2, RoundingMode.HALF_UP));
        kalkulationen.save(k);
        aufschlaege.loescheJahr(jahr);
        aufschlaege.flush();
        neu.values().forEach(aufschlaege::save);
    }

    /**
     * Überschreibt den Jahresbetrag einer Kostenzeile; {@code null} = wieder automatisch.
     * Schlüssel nur {@code BWA:<KOSTENGRUPPE>} oder {@code KS:<id einer Kostenstelle>}.
     */
    @Transactional
    public void setzeEigenenBetrag(int jahr, String schluessel, BigDecimal betrag) {
        pruefeSchluessel(schluessel);
        if (betrag != null && !zwischen(betrag, BigDecimal.ZERO, BETRAG_MAX)) {
            throw ungueltig("Der Betrag muss zwischen 0 und 10.000.000 € liegen.");
        }
        var vorhanden = eigene.findByJahrAndSchluessel(jahr, schluessel);
        if (betrag == null) {
            vorhanden.ifPresent(eigene::delete);
            return;
        }
        StundensatzGemeinkostenEigen eintrag = vorhanden.orElseGet(StundensatzGemeinkostenEigen::new);
        eintrag.setJahr(jahr);
        eintrag.setSchluessel(schluessel);
        eintrag.setBetragJahr(betrag.setScale(2, RoundingMode.HALF_UP));
        eigene.save(eintrag);
    }

    private void pruefeSchluessel(String schluessel) {
        boolean gueltig = false;
        if (schluessel != null && schluessel.length() <= SCHLUESSEL_MAX) {
            if (schluessel.startsWith("BWA:")) {
                BwaKostengruppe gruppe = BwaKostengruppe.lies(schluessel.substring(4));
                gueltig = gruppe != null && gruppe.name().equals(schluessel.substring(4));
            } else if (schluessel.startsWith("KS:")) {
                String id = schluessel.substring(3);
                gueltig = !id.isEmpty() && id.length() <= 18 && id.chars().allMatch(c -> c >= '0' && c <= '9')
                        && kostenstellen.existsById(Long.parseLong(id));
            }
        }
        if (!gueltig) {
            throw ungueltig("Diese Kostenzeile gibt es nicht.");
        }
    }

    private static boolean zwischen(BigDecimal wert, BigDecimal min, BigDecimal max) {
        return wert != null && wert.compareTo(min) >= 0 && wert.compareTo(max) <= 0;
    }

    static ResponseStatusException ungueltig(String meldung) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, meldung);
    }
}
