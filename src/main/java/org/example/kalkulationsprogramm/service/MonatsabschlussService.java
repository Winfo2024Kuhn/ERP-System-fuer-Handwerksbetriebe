package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.domain.MonatsSaldo;
import org.example.kalkulationsprogramm.domain.MonatsabschlussAudit;
import org.example.kalkulationsprogramm.dto.MonatsabschlussDto;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.MonatsSaldoRepository;
import org.example.kalkulationsprogramm.repository.MonatsabschlussAuditRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

/**
 * Monatsabschluss: einen vergangenen Monat festschreiben (mit eingefrorener Aufteilung der Abwesenheiten)
 * und wieder öffnen, jeweils mit Eintrag im Verlauf ({@link MonatsabschlussAudit}).
 * <p>
 * Festgeschriebene Monate rechnet niemand mehr neu: {@link MonatsSaldoService} liefert sie unverändert,
 * Invalidierung lässt sie stehen. Abschluss und Öffnen laufen unter derselben Mitarbeiter-Sperre wie
 * Cache-Schreiben und Invalidierung ({@link MonatsSaldoSperre}).
 */
@Service
@RequiredArgsConstructor
public class MonatsabschlussService {

    private final MonatsSaldoService saldoService;
    private final MonatsSaldoSperre sperre;
    private final MonatsSaldoRepository monatsSaldoRepository;
    private final AbwesenheitRepository abwesenheitRepository;
    private final MitarbeiterRepository mitarbeiterRepository;
    private final MonatsabschlussAuditRepository auditRepository;
    private final MonatsabschlussBerechtigungService berechtigungService;

    /** Stand eines Monats, auf Wunsch samt Verlauf (nur für Admins); ein offener vergangener Monat wird dabei gecacht. */
    @Transactional
    public MonatsabschlussDto status(Long id, int jahr, int monat, boolean mitVerlauf) {
        MonatsSaldoService.validiereMonat(id, jahr, monat);
        if (!mitarbeiterRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Mitarbeiter nicht gefunden");
        }
        return statusDto(id, jahr, monat, saldoService.ladeOderBerechne(id, jahr, monat), mitVerlauf);
    }

    @Transactional
    public MonatsabschlussDto abschliessen(Long id, int jahr, int monat, Authentication authentication) {
        return abschliessenIntern(id, jahr, monat, authentication, true);
    }

    /** Sammelabschluss ohne eine zusätzliche Verlaufsabfrage pro Mitarbeiter. */
    @Transactional
    public MonatsabschlussDto abschliessenOhneVerlauf(Long id, int jahr, int monat, Authentication authentication) {
        return abschliessenIntern(id, jahr, monat, authentication, false);
    }

    private MonatsabschlussDto abschliessenIntern(Long id, int jahr, int monat,
                                                 Authentication authentication, boolean mitVerlauf) {
        Mitarbeiter akteur = berechtigungService.verlangeAkteur(authentication);
        MonatsSaldoService.validiereMonat(id, jahr, monat);
        if (!YearMonth.of(jahr, monat).isBefore(YearMonth.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Nur vergangene Monate können abgeschlossen werden");
        }
        Mitarbeiter ziel = sperre.sperreMitarbeiter(id);
        pruefeAbschlussFaehig(ziel);
        MonatsSaldo saldo = sperre.gesperrterSaldo(id, jahr, monat).orElse(null);
        if (saldo != null && Boolean.TRUE.equals(saldo.getFestgeschrieben())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Dieser Monat ist bereits abgeschlossen");
        }
        // Calculate and persist within this TX: no REQUIRES_NEW under the employee lock.
        saldo = saldoService.berechneUndSpeichere(id, jahr, monat);
        sichereAbwesenheitsDetails(id, jahr, monat, saldo);
        LocalDateTime zeitpunkt = LocalDateTime.now();
        saldo.setFestgeschrieben(true);
        saldo.setFestgeschriebenAm(zeitpunkt);
        saldo.setFestgeschriebenVon(akteur);
        monatsSaldoRepository.saveAndFlush(saldo);
        auditRepository.save(new MonatsabschlussAudit(ziel, jahr, monat,
                MonatsabschlussAudit.Aktion.ABSCHLIESSEN, akteur, zeitpunkt));
        return statusDto(id, jahr, monat, saldo, mitVerlauf);
    }

    private static void pruefeAbschlussFaehig(Mitarbeiter ziel) {
        if (ziel.getArt() != MitarbeiterArt.MENSCH) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "System-Mitarbeiter haben keinen Monatsabschluss");
        }
        if (Boolean.TRUE.equals(ziel.getIstGeschaeftsfuehrer())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Geschäftsführer führen kein Zeitkonto und haben keinen Monatsabschluss");
        }
        if (!Boolean.TRUE.equals(ziel.getFuehrtZeitkonto())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Mitarbeiter ohne Zeiterfassung haben keinen Monatsabschluss");
        }
    }

    @Transactional
    public MonatsabschlussDto oeffnen(Long id, int jahr, int monat, Authentication authentication) {
        Mitarbeiter akteur = berechtigungService.verlangeAkteur(authentication);
        MonatsSaldoService.validiereMonat(id, jahr, monat);
        Mitarbeiter ziel = sperre.sperreMitarbeiter(id);
        MonatsSaldo saldo = sperre.gesperrterSaldo(id, jahr, monat).orElse(null);
        if (saldo == null || !Boolean.TRUE.equals(saldo.getFestgeschrieben())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Dieser Monat ist bereits offen");
        }
        saldo.setFestgeschrieben(false);
        saldo.setFestgeschriebenAm(null);
        saldo.setFestgeschriebenVon(null);
        saldo.setGueltig(false);
        monatsSaldoRepository.saveAndFlush(saldo);
        auditRepository.save(new MonatsabschlussAudit(ziel, jahr, monat,
                MonatsabschlussAudit.Aktion.OEFFNEN, akteur, LocalDateTime.now()));
        return statusDto(id, jahr, monat, saldoService.berechneUndSpeichere(id, jahr, monat), true);
    }

    private MonatsabschlussDto statusDto(Long id, int jahr, int monat, MonatsSaldo saldo, boolean mitVerlauf) {
        monatsSaldoRepository.flush();
        return new MonatsabschlussDto(id, jahr, monat,
                saldo != null && Boolean.TRUE.equals(saldo.getFestgeschrieben()),
                saldo == null ? null : saldo.getVersion(),
                saldo == null ? null : saldo.getFestgeschriebenAm(),
                saldo == null || saldo.getFestgeschriebenVon() == null ? null : saldo.getFestgeschriebenVon().getId(),
                saldo.getIstStunden(), saldo.getSollStunden(), saldo.getAbwesenheitsStunden(),
                saldo.getFeiertagsStunden(), saldo.getKorrekturStunden(), saldo.getGesamtIst(), saldo.getDifferenz(),
                mitVerlauf ? verlauf(id, jahr, monat) : List.of());
    }

    private List<MonatsabschlussDto.Audit> verlauf(Long id, int jahr, int monat) {
        return auditRepository.findByMitarbeiterIdAndJahrAndMonatOrderByZeitpunktAscIdAsc(id, jahr, monat)
                .stream().map(a -> new MonatsabschlussDto.Audit(a.getId(), a.getAktion().name(),
                        a.getAkteur().getId(), a.getAkteur().getVorname() + " " + a.getAkteur().getNachname(),
                        a.getZeitpunkt())).toList();
    }

    /** Wird ausschließlich beim Abschluss unter dem bestehenden Mitarbeiterlock ausgeführt. */
    private void sichereAbwesenheitsDetails(Long id, int jahr, int monat, MonatsSaldo saldo) {
        BigDecimal urlaub = BigDecimal.ZERO;
        BigDecimal krankheit = BigDecimal.ZERO;
        BigDecimal fortbildung = BigDecimal.ZERO;
        BigDecimal zeitausgleich = BigDecimal.ZERO;
        BigDecimal krankengeld = BigDecimal.ZERO;
        BigDecimal wiedereingliederung = BigDecimal.ZERO;
        YearMonth zeitraum = YearMonth.of(jahr, monat);
        for (var gruppe : abwesenheitRepository.sumStundenNachTypUndPhase(id,
                zeitraum.atDay(1), zeitraum.atEndOfMonth())) {
            BigDecimal stunden = gruppe.getStunden() == null ? BigDecimal.ZERO : gruppe.getStunden();
            switch (gruppe.getTyp()) {
                case URLAUB -> urlaub = urlaub.add(stunden);
                case FORTBILDUNG -> fortbildung = fortbildung.add(stunden);
                case ZEITAUSGLEICH -> zeitausgleich = zeitausgleich.add(stunden);
                case KRANKHEIT -> {
                    if (gruppe.getPhaseTyp() == LangzeitkrankmeldungPhaseTyp.KRANKENGELD) {
                        krankengeld = krankengeld.add(stunden);
                    } else if (gruppe.getPhaseTyp() == LangzeitkrankmeldungPhaseTyp.WIEDEREINGLIEDERUNG) {
                        wiedereingliederung = wiedereingliederung.add(stunden);
                    } else {
                        krankheit = krankheit.add(stunden);
                    }
                }
            }
        }
        // Zeitausgleich wird eigens gespeichert, steckt aber nicht in der Ist-Gutschrift abwesenheitsStunden.
        BigDecimal summe = urlaub.add(krankheit).add(fortbildung).add(krankengeld).add(wiedereingliederung);
        if (summe.compareTo(saldo.getAbwesenheitsStunden()) != 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Die Abwesenheitsdetails stimmen nicht mit den Monatsstunden überein. Bitte den Monat neu laden.");
        }
        saldo.setUrlaubStunden(urlaub);
        saldo.setKrankheitStunden(krankheit);
        saldo.setFortbildungStunden(fortbildung);
        saldo.setZeitausgleichStunden(zeitausgleich);
        saldo.setKrankengeldStunden(krankengeld);
        saldo.setWiedereingliederungStunden(wiedereingliederung);
    }
}
