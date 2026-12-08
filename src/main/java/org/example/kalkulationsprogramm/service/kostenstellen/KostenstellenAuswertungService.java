package org.example.kalkulationsprogramm.service.kostenstellen;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstelleAuswertungDto;
import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstelleKennzahlenDto;
import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstellenBuchungDto;
import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstellenBuchungenSeiteDto;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Filter;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.JahresSumme;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.MonatsSumme;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Sicht;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Sortierung;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Summe;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.kostenstellen.KostenstellenBuchungsAnfrage.Zeitraum;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Kosten je Kostenstelle: Übersicht aller Kostenstellen eines Jahres und die Detailseite einer
 * Kostenstelle (Kennzahlen, Buchungsliste, Export). Gerechnet wird in der Datenbank
 * ({@link KostenstellenBuchungRepositoryErweiterung}, dort steht auch die Zeitraum-Regel mit der
 * Kostenstreckung); Übersicht und Detailseite nutzen dieselbe Abfrage und zeigen deshalb dieselben
 * Summen.
 *
 * <p>Jeder sieht nur, was er auch sonst sehen darf: Lieferanten-Dokumente der für ihn sichtbaren
 * Arten, Belege nur mit dem Recht „Belege sehen“ ({@link #sicht}). Was fehlt, fehlt auch in den
 * Summen.</p>
 */
@Service
@RequiredArgsConstructor
public class KostenstellenAuswertungService {

    static final int LIEFERANTEN_ANZAHL = 5;
    /** Obergrenze der Zeilen im Export. */
    static final int EXPORT_MAX = 10_000;

    private final KostenstelleRepository kostenstelleRepository;
    private final LieferantenRepository lieferantenRepository;
    private final LieferantDokumentZugriffService zugriffService;
    private final BelegZugriff belegZugriff;

    /** Fertige CSV-Datei samt sicherem Dateinamen. */
    public record ExportDatei(String dateiname, byte[] inhalt) {
    }

    /** Was der Aufrufer sehen darf; leer, wenn er nicht angemeldet ist (der Controller antwortet mit 401). */
    public Optional<Sicht> sicht(String token, Authentication auth) {
        return zugriffService.sichtbareTypen(token, auth).map(typen -> {
            Mitarbeiter aufrufer = belegZugriff.aufrufer(token, auth);
            return new Sicht(typen, aufrufer != null && belegZugriff.darfSehen(aufrufer));
        });
    }

    /** Alle aktiven Kostenstellen mit Summe des Jahres (optional eines Monats), Vorjahr und Anzahl. */
    @Transactional(readOnly = true)
    public List<KostenstelleAuswertungDto> auswertung(int jahr, Integer monat, Sicht sicht) {
        Map<Long, JahresSumme> summen = kostenstelleRepository.jahresSummenJeKostenstelle(sicht, jahr, monat).stream()
                .collect(Collectors.toMap(JahresSumme::kostenstelleId, Function.identity()));
        JahresSumme leer = new JahresSumme(0, BigDecimal.ZERO, BigDecimal.ZERO, 0);
        return kostenstelleRepository.findByAktivTrueOrderBySortierungAsc().stream().map(ks -> {
            JahresSumme s = summen.getOrDefault(ks.getId(), leer);
            return new KostenstelleAuswertungDto(ks.getId(), ks.getBezeichnung(), ks.getTyp().name(),
                    ks.getBeschreibung(), ks.isIstFixkosten(), ks.isIstInvestition(), s.summe(), s.summeVorjahr(),
                    s.anzahl());
        }).toList();
    }

    /** Kennzahlen der Detailseite; ohne Jahr nur die Kostenstelle und die Buchungen ohne Datum. */
    @Transactional(readOnly = true)
    public KostenstelleKennzahlenDto kennzahlen(long kostenstelleId, Zeitraum zeitraum, Sicht sicht) {
        Kostenstelle ks = lade(kostenstelleId);
        var kopf = new KostenstelleKennzahlenDto.Kostenstelle(ks.getId(), ks.getBezeichnung(), ks.getTyp().name(),
                ks.getBeschreibung(), ks.isAktiv());
        long ohneDatum = kostenstelleRepository.zaehleBuchungenOhneDatum(sicht, kostenstelleId);
        if (zeitraum.jahr() == null) {
            return new KostenstelleKennzahlenDto(kopf, null, null, null, null, null, ohneDatum, List.of(),
                    List.of());
        }
        int jahr = zeitraum.jahr();
        Filter filter = Filter.zeitraum(kostenstelleId, jahr, zeitraum.monat());
        Summe summe = kostenstelleRepository.summiereBuchungen(sicht, filter);
        Summe vorjahr = kostenstelleRepository.summiereBuchungen(sicht,
                Filter.zeitraum(kostenstelleId, jahr - 1, zeitraum.monat()));
        var lieferanten = kostenstelleRepository.groessteLieferanten(sicht, filter, LIEFERANTEN_ANZAHL).stream()
                .map(l -> new KostenstelleKennzahlenDto.Lieferant(l.lieferantId(), l.name(), l.summe(), l.anzahl()))
                .toList();
        return new KostenstelleKennzahlenDto(kopf, jahr, zeitraum.monat(), summe.summe(), vorjahr.summe(),
                summe.anzahl(), ohneDatum, zwoelfMonate(kostenstelleRepository.monatsSummen(sicht, kostenstelleId,
                        jahr)), lieferanten);
    }

    /** Eine Seite der Buchungsliste; Anzahl und Summe gelten für alle Treffer des Filters. */
    @Transactional(readOnly = true)
    public KostenstellenBuchungenSeiteDto buchungen(long kostenstelleId, KostenstellenBuchungsAnfrage anfrage,
            Sicht sicht) {
        lade(kostenstelleId);
        Filter filter = anfrage.filter(kostenstelleId);
        List<KostenstellenBuchungDto> eintraege = kostenstelleRepository.findeBuchungen(sicht, filter,
                anfrage.sortierung(), anfrage.versatz(), anfrage.seitenGroesse()).stream()
                .map(KostenstellenBuchungAbbildung::zuDto).toList();
        Summe summe = kostenstelleRepository.summiereBuchungen(sicht, filter);
        String lieferantName = anfrage.lieferantId() == null ? null
                : lieferantenRepository.findById(anfrage.lieferantId()).map(Lieferanten::getLieferantenname)
                        .orElse(null);
        return new KostenstellenBuchungenSeiteDto(eintraege, summe.anzahl(), summe.summe(), anfrage.seite(),
                anfrage.seitenGroesse(), lieferantName);
    }

    /** Alle Treffer des Filters als CSV für Excel, höchstens {@value #EXPORT_MAX} Zeilen. */
    @Transactional(readOnly = true)
    public ExportDatei export(long kostenstelleId, KostenstellenBuchungsAnfrage anfrage, Sicht sicht) {
        Kostenstelle ks = lade(kostenstelleId);
        List<KostenstellenBuchungDto> eintraege = kostenstelleRepository.findeBuchungen(sicht,
                anfrage.filter(kostenstelleId), anfrage.sortierung(), 0, EXPORT_MAX).stream()
                .map(KostenstellenBuchungAbbildung::zuDto).toList();
        return new ExportDatei(KostenstellenBuchungenCsv.dateiname(ks.getBezeichnung(), anfrage.jahr()),
                KostenstellenBuchungenCsv.erstelle(eintraege));
    }

    /** Auch gelöschte (ausgeblendete) Kostenstellen bleiben lesbar – ihre Buchungen gibt es ja weiter. */
    private Kostenstelle lade(long kostenstelleId) {
        return kostenstelleRepository.findById(kostenstelleId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Kostenstelle gibt es nicht mehr."));
    }

    private static List<KostenstelleKennzahlenDto.Monat> zwoelfMonate(List<MonatsSumme> summen) {
        Map<Integer, MonatsSumme> jeMonat = summen.stream()
                .collect(Collectors.toMap(MonatsSumme::monat, Function.identity()));
        List<KostenstelleKennzahlenDto.Monat> monate = new ArrayList<>(12);
        for (int monat = 1; monat <= 12; monat++) {
            MonatsSumme s = jeMonat.get(monat);
            monate.add(s == null ? new KostenstelleKennzahlenDto.Monat(monat, BigDecimal.ZERO, BigDecimal.ZERO)
                    : new KostenstelleKennzahlenDto.Monat(monat, s.summe(), s.summeVorjahr()));
        }
        return monate;
    }
}
