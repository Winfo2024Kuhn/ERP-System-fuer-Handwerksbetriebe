package org.example.kalkulationsprogramm.service.bgbescheid;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.Objects;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.BgBeitragsbescheid;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBescheidDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.BgBeitragsbescheidRepository;
import org.example.kalkulationsprogramm.service.pdf.HochgeladenePdf;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Trägt BG-Beitragsbescheide ein und korrigiert sie. Höchstens ein Bescheid je Jahr: Ein neuer Bescheid
 * für ein Jahr, das schon einen hat, ist ein Korrekturbescheid und ersetzt Werte und PDF. Vor jeder
 * Änderung sichert {@link BgBescheidFassungen} den alten Stand in derselben Transaktion. Es wird nie
 * etwas gelöscht – weder Bescheid noch PDF.
 */
@Service
@RequiredArgsConstructor
public class BgBescheidSpeichern {

    static final String PDF_FEHLT = "Bitte den Bescheid als PDF anhängen.";

    private final BgBeitragsbescheidRepository repository;
    private final BgBescheidFassungen fassungen;
    private final BgBescheidDateiablage dateiablage;
    private final BgBescheidAnzeige anzeige;
    private final Clock clock;

    private record Werte(int jahr, BigDecimal beitrag, BigDecimal lohnsumme) {
    }

    /**
     * Neuer Bescheid oder Korrekturbescheid für ein Jahr; die PDF ist Pflicht. Trägt ein zweiter Benutzer
     * gleichzeitig dasselbe Jahr ein, greift die Eindeutigkeit in der Datenbank: Meldung wie beim Ändern.
     *
     * @param bearbeiter Anzeigename des angemeldeten Benutzers („geändert von“)
     */
    @Transactional
    public BgBescheidDto eintragen(String jahr, String beitrag, String lohnsumme, MultipartFile datei,
            String bearbeiter) {
        Werte werte = werte(jahr, beitrag, lohnsumme);
        if (datei == null || datei.isEmpty()) {
            throw new UngueltigeEingabeException(PDF_FEHLT);
        }
        HochgeladenePdf.Geprueft pdf = HochgeladenePdf.pruefe(datei);
        LocalDateTime jetzt = LocalDateTime.now(clock);
        BgBeitragsbescheid bescheid = repository.findByJahr(werte.jahr()).orElse(null);
        if (bescheid == null) {
            bescheid = new BgBeitragsbescheid();
            bescheid.setEingetragenAm(jetzt);
        } else {
            fassungen.sichere(bescheid, bearbeiter);
        }
        uebernimm(bescheid, werte, pdf, jetzt, bearbeiter);
        return anzeige.dto(speichere(bescheid));
    }

    /**
     * Korrigiert einen Bescheid; ohne neue PDF bleibt die alte. Ändert sich nichts, wird nichts gespeichert.
     * 404 ohne Bescheid, 400, wenn das neue Jahr schon einen anderen Bescheid hat.
     */
    @Transactional
    public BgBescheidDto aendern(Long id, String jahr, String beitrag, String lohnsumme, MultipartFile datei,
            String bearbeiter) {
        BgBeitragsbescheid bescheid = id == null ? null : repository.findById(id).orElse(null);
        if (bescheid == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Bescheid nicht gefunden.");
        }
        Werte werte = werte(jahr, beitrag, lohnsumme);
        HochgeladenePdf.Geprueft pdf = datei == null || datei.isEmpty() ? null : HochgeladenePdf.pruefe(datei);
        boolean neuesJahr = !Objects.equals(bescheid.getJahr(), werte.jahr());
        if (neuesJahr && repository.findByJahr(werte.jahr()).isPresent()) {
            throw schonEingetragen(werte.jahr());
        }
        if (!neuesJahr && pdf == null && gleich(bescheid.getBeitrag(), werte.beitrag())
                && gleich(bescheid.getLohnsumme(), werte.lohnsumme())) {
            return anzeige.dto(bescheid);
        }
        fassungen.sichere(bescheid, bearbeiter);
        uebernimm(bescheid, werte, pdf, LocalDateTime.now(clock), bearbeiter);
        return anzeige.dto(speichere(bescheid));
    }

    /** Speichert sofort, damit eine Verletzung der Eindeutigkeit (Jahr) hier auffällt und verständlich wird. */
    private BgBeitragsbescheid speichere(BgBeitragsbescheid bescheid) {
        try {
            return repository.saveAndFlush(bescheid);
        } catch (DataIntegrityViolationException e) {
            throw schonEingetragen(bescheid.getJahr());
        }
    }

    private static UngueltigeEingabeException schonEingetragen(int jahr) {
        return new UngueltigeEingabeException("Für " + jahr
                + " ist schon ein Bescheid eingetragen. Bitte dort korrigieren.");
    }

    private Werte werte(String jahr, String beitrag, String lohnsumme) {
        return new Werte(BgBescheidEingaben.jahr(jahr, Year.now(clock).getValue()),
                BgBescheidEingaben.beitrag(beitrag), BgBescheidEingaben.lohnsumme(lohnsumme));
    }

    private void uebernimm(BgBeitragsbescheid bescheid, Werte werte, HochgeladenePdf.Geprueft pdf,
            LocalDateTime jetzt, String bearbeiter) {
        bescheid.setJahr(werte.jahr());
        bescheid.setBeitrag(werte.beitrag());
        bescheid.setLohnsumme(werte.lohnsumme());
        bescheid.setGeaendertAm(jetzt);
        bescheid.setGeaendertVon(FrontendUserPrincipal.bereinigterName(bearbeiter));
        if (pdf != null) {
            bescheid.setPdfDateiname(dateiablage.speichereBisZumRollback(pdf.inhalt()));
            bescheid.setPdfOriginalname(pdf.anzeigeName());
        }
    }

    private static boolean gleich(BigDecimal a, BigDecimal b) {
        return a != null && b != null && a.compareTo(b) == 0;
    }
}
