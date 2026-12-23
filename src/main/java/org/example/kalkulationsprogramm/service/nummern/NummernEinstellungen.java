package org.example.kalkulationsprogramm.service.nummern;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;

import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernProtokoll;
import org.example.kalkulationsprogramm.domain.NummernRegel;
import org.example.kalkulationsprogramm.domain.NummernZaehler;
import org.example.kalkulationsprogramm.dto.Nummern.DokumentPraefixDto;
import org.example.kalkulationsprogramm.dto.Nummern.NummernProtokollSeiteDto;
import org.example.kalkulationsprogramm.dto.Nummern.NummernRegelDto;
import org.example.kalkulationsprogramm.dto.Nummern.NummernRegelnDto;
import org.example.kalkulationsprogramm.dto.Nummern.NummernVorschauDto;
import org.example.kalkulationsprogramm.dto.Nummern.NummernVorschauDto.Beispiel;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.NummernProtokollRepository;
import org.example.kalkulationsprogramm.repository.NummernRegelRepository;
import org.example.kalkulationsprogramm.repository.NummernZaehlerRepository;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Einstellungen → Nummern für Belege: Regeln lesen und speichern, Vorschau, Änderungsprotokoll. Eine
 * Änderung gilt nur für neue Nummern; vergebene werden nie umgeschrieben.
 */
@Service
@RequiredArgsConstructor
public class NummernEinstellungen {

    static final String VERALTET = "Diese Einstellung wurde inzwischen geändert. Bitte lade die Seite neu und versuche es noch einmal.";
    static final String NICHTS_FREI = "Ab hier ist keine freie Nummer in Sicht. Bitte trage eine höhere nächste Nummer ein.";
    static final long HOECHSTE_EINGABE = 999_999_999L;
    private static final int MAX_PROTOKOLL_SEITE = 50;

    private final NummernRegelRepository regelRepository;
    private final NummernZaehlerRepository zaehlerRepository;
    private final NummernProtokollRepository protokollRepository;
    private final NummernBeispiele beispiele;
    private final Clock clock;

    @Transactional(readOnly = true)
    public NummernRegelnDto lade() {
        return new NummernRegelnDto(Arrays.stream(NummernBereich.values())
                .map(bereich -> dto(regelRepository.findById(bereich).orElseGet(() -> ausgeliefert(bereich)))).toList());
    }

    /**
     * Speichert eine Regel und protokolliert, was sich geändert hat. Ohne echte Änderung bleibt alles, wie
     * es ist, auch die Version.
     *
     * @throws UngueltigeEingabeException 400, wenn die Regel nicht passt
     * @throws ResponseStatusException    409, wenn jemand anders schneller war
     */
    @Transactional
    public NummernRegelDto speichere(String bereichName, NummernRegelDto dto, String benutzer) {
        NummernBereich bereich = bereich(bereichName);
        if (dto == null) {
            throw new UngueltigeEingabeException("Es wurden keine Angaben geschickt.");
        }
        NummernRegel regel = regelRepository.sperre(bereich).orElseGet(() -> ausgeliefert(bereich));
        if (dto.version() == null || dto.version() != regel.getVersion()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, VERALTET);
        }
        NummernRegelWerte bisher = NummernRegeln.werte(regel);
        NummernRegelWerte neu = NummernRegelPruefung.pruefe(bisher, dto);
        List<String> aenderungen = NummernTexte.unterschiede(bisher, neu);
        aenderungen.addAll(setzeNaechsteNummer(neu, dto.naechsteNummer()));
        if (!aenderungen.isEmpty()) {
            NummernRegeln.uebernimm(regel, neu);
            regel.setVersion(regel.getVersion() + 1);
            regelRepository.save(regel);
            protokollRepository.save(new NummernProtokoll(LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS),
                    kuerze(benutzer), bereich, String.join("; ", aenderungen)));
        }
        return dto(regel);
    }

    /** Prüft einen Entwurf und zeigt Beispiele; verbraucht nie eine Nummer. */
    @Transactional(readOnly = true)
    public NummernVorschauDto vorschau(String bereichName, NummernRegelDto dto) {
        NummernBereich bereich = bereich(bereichName);
        if (dto == null) {
            return NummernVorschauDto.ungueltig("Es wurden keine Angaben geschickt.");
        }
        NummernRegelWerte bisher = NummernRegeln.werte(regelRepository.findById(bereich).orElseGet(() -> ausgeliefert(bereich)));
        try {
            NummernRegelWerte entwurf = NummernRegelPruefung.pruefe(bisher, dto);
            LocalDate heute = LocalDate.now(clock);
            Long naechste;
            if (NummernBeispiele.zaehltGemeinsam(entwurf) && dto.naechsteNummer() != null) {
                naechste = dto.naechsteNummer();
                pruefeNaechste(entwurf, heute, naechste, hoechsteVergebene(entwurf, heute));
            } else {
                naechste = beispiele.naechsteNummer(entwurf, heute);
            }
            List<Beispiel> zeilen = beispiele.zu(entwurf, heute, naechste);
            boolean nichtsFrei = NummernBeispiele.zaehltGemeinsam(entwurf) && zeilen.isEmpty();
            return new NummernVorschauDto(true, null, naechste,
                    NummernTexte.zaehlung(entwurf) + (nichtsFrei ? " " + NICHTS_FREI : ""), zeilen);
        } catch (UngueltigeEingabeException e) {
            return NummernVorschauDto.ungueltig(e.getMessage());
        } catch (ResponseStatusException e) {
            return NummernVorschauDto.ungueltig(e.getReason());
        }
    }

    /** Eine Seite des Protokolls, neueste zuerst. */
    @Transactional(readOnly = true)
    public NummernProtokollSeiteDto protokoll(int page, int size) {
        Page<NummernProtokoll> seite = protokollRepository.findAll(
                SeitenAnfrage.von(page, size, MAX_PROTOKOLL_SEITE, Sort.by(Sort.Direction.DESC, "id")));
        return new NummernProtokollSeiteDto(seite.getContent().stream()
                .map(e -> new NummernProtokollSeiteDto.Eintrag(e.getId(), e.getZeitpunkt(), e.getBenutzer(),
                        e.getBereich().name(), e.getBeschreibung())).toList(),
                seite.getNumber(), seite.getSize(), seite.getTotalElements());
    }

    /** Setzt die nächste Zahl des laufenden Zeitraums; liefert den Protokolltext oder nichts. */
    private List<String> setzeNaechsteNummer(NummernRegelWerte regel, Long gewuenscht) {
        LocalDate heute = LocalDate.now(clock);
        if (gewuenscht == null || !NummernBeispiele.zaehltGemeinsam(regel) || beispiele.istVorschlag(regel, heute, gewuenscht)) {
            return List.of();
        }
        NummernZaehler zaehler = zaehlerRepository.sperreOderLegeAn(regel.bereich(), regel.zeitraum(heute),
                NummernZaehler.GANZER_BETRIEB, regel.ersteZahl());
        pruefeNaechste(regel, heute, gewuenscht, zaehler.getHoechsteVergebene());
        long bisher = zaehler.getNaechste();
        zaehler.setNaechste(gewuenscht);
        zaehlerRepository.save(zaehler);
        String zeitraum = regel.zeitraum(heute);
        return List.of("Nächste Nummer" + (zeitraum.isEmpty() ? "" : " (" + zeitraum + ")") + ": " + bisher + " → " + gewuenscht);
    }

    private Long hoechsteVergebene(NummernRegelWerte regel, LocalDate tag) {
        return zaehlerRepository.findeStand(regel.bereich(), regel.zeitraum(tag), NummernZaehler.GANZER_BETRIEB)
                .map(NummernZaehlerRepository.Stand::hoechsteVergebene).orElse(null);
    }

    /** Braucht keine Suche nach einer freien Zahl: Eine höhere Zahl ist auch dann erlaubt, wenn sonst nichts frei ist. */
    private void pruefeNaechste(NummernRegelWerte regel, LocalDate tag, long gewuenscht, Long hoechsteVergebene) {
        long kleinste = hoechsteVergebene == null ? regel.ersteZahl() : hoechsteVergebene + 1;
        if (gewuenscht < kleinste && !beispiele.istVorschlag(regel, tag, gewuenscht)) {
            throw new UngueltigeEingabeException(kleinste <= 1
                    ? "Die nächste Nummer muss mindestens " + kleinste + " sein."
                    : "Die nächste Nummer muss größer als " + (kleinste - 1) + " sein, bis dahin sind die Nummern schon vergeben.");
        }
        if (gewuenscht > HOECHSTE_EINGABE) {
            throw new UngueltigeEingabeException("Die nächste Nummer ist zu groß.");
        }
    }

    private NummernRegelDto dto(NummernRegel regel) {
        NummernRegelWerte werte = NummernRegeln.werte(regel);
        List<DokumentPraefixDto> praefixe = werte.dokumentPraefixe().entrySet().stream()
                .map(e -> new DokumentPraefixDto(e.getKey().name(), NummernTexte.typ(e.getKey()), e.getValue())).toList();
        return new NummernRegelDto(werte.bereich().name(), werte.format().name(), werte.muster(), werte.praefix(),
                werte.suffix(), werte.zaehltNeu().name(), werte.zaehltJe().name(), werte.ersteZahl(),
                beispiele.naechsteNummer(werte, LocalDate.now(clock)), werte.folgedokumenteUebernehmen(), praefixe,
                regel.getVersion());
    }

    private static NummernRegel ausgeliefert(NummernBereich bereich) {
        NummernRegel regel = new NummernRegel();
        NummernRegeln.uebernimm(regel, NummernRegelWerte.auslieferung(bereich));
        return regel;
    }

    private static String kuerze(String benutzer) {
        String name = benutzer == null || benutzer.isBlank() ? "Unbekannt" : benutzer.strip();
        return name.length() <= NummernProtokoll.MAX_BENUTZER ? name : name.substring(0, NummernProtokoll.MAX_BENUTZER);
    }

    private static NummernBereich bereich(String name) {
        return Arrays.stream(NummernBereich.values()).filter(bereich -> bereich.name().equals(name)).findFirst()
                .orElseThrow(() -> new UngueltigeEingabeException("Diese Nummern gibt es nicht. Bitte lade die Seite neu."));
    }
}
