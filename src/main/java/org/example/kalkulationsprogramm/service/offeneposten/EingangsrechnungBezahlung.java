package org.example.kalkulationsprogramm.service.offeneposten;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.offeneposten.BezahltAnfrage;
import org.example.kalkulationsprogramm.dto.offeneposten.EingangsrechnungDto;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelBezahltAnfrage;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelBezahltErgebnis;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungenJeLieferant;
import org.example.kalkulationsprogramm.service.wareneingang.RechnungsRueckstellung;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Haken „Bezahlt“ in den Offenen Posten mit dem tatsächlich gezahlten Bruttobetrag (Issue #545) –
 * einzeln, nachträglich geändert und gesammelt nach der Sammelüberweisung (Issue #546).
 *
 * <p>Sichtbarkeit wie die Liste {@code GET /eingang}: Rechnungen, deren Dokumenttyp der Aufrufer nicht
 * sehen darf, und – wer nur „Rechnungen sehen“ hat – nicht genehmigte gibt es für ihn nicht (404).
 * Jedes Speichern eines Betrags setzt „Betrag bestätigen“ zurück. Bei Gutschriften wird kein Betrag
 * erfasst (400), der Haken allein geht.
 */
@Service
@RequiredArgsConstructor
public class EingangsrechnungBezahlung {

    static final String NICHT_BEZAHLT = "Die Rechnung ist noch nicht als bezahlt markiert.";
    static final String BEZAHLT_AM_UNGUELTIG = "Bitte gib ein gültiges Bezahldatum an.";
    static final String GUTSCHRIFT_OHNE_BETRAG = "Bei Gutschriften wird kein Betrag erfasst.";

    private final LieferantGeschaeftsdokumentRepository repository;
    private final LieferantDokumentZugriffService zugriffService;
    private final RechnungsGenehmigungRecht recht;
    private final EingangsrechnungAnzeige anzeige;
    private final BankverbindungenJeLieferant bankverbindungen;
    private final RechnungsRueckstellung rueckstellung;
    private final Clock clock;

    /**
     * Haken setzen oder herausnehmen. Ohne Betrag gilt der Vorschlag (Skonto, wenn die Frist heute
     * noch läuft, sonst brutto); Gutschriften bekommen nur den Haken.
     */
    @Transactional
    public EingangsrechnungDto setzeBezahlt(Long id, BezahltAnfrage anfrage, String token, Authentication auth) {
        RechnungsGenehmigungRecht.Sicht sicht = recht.sicht(token, auth);
        LieferantGeschaeftsdokument gd = ladeSichtbar(id, sicht, token, auth);
        LocalDate heute = LocalDate.now(clock);
        if (anfrage != null && Boolean.TRUE.equals(anfrage.bezahlt())) {
            if (anfrage.gezahltBrutto() != null) {
                pruefeKeineGutschrift(gd);
            }
            BigDecimal betrag = anfrage.gezahltBrutto() != null
                    ? GezahltBetrag.pruefe(anfrage.gezahltBrutto(), GezahltBetrag.MELDUNG)
                    : gd.vorschlagGezahlt(heute);
            gd.bezahleVonHand(betrag, heute);
        } else {
            gd.nimmBezahltZurueck();
        }
        repository.save(gd);
        return anzeige.eine(gd, sicht.darfGenehmigen());
    }

    /** Betrag einer schon bezahlten Rechnung ändern (nicht bei Gutschriften). */
    @Transactional
    public EingangsrechnungDto aendereGezahlt(Long id, BigDecimal gezahltBrutto, String token, Authentication auth) {
        RechnungsGenehmigungRecht.Sicht sicht = recht.sicht(token, auth);
        LieferantGeschaeftsdokument gd = ladeSichtbar(id, sicht, token, auth);
        pruefeKeineGutschrift(gd);
        BigDecimal betrag = GezahltBetrag.pruefe(gezahltBrutto, GezahltBetrag.MELDUNG);
        if (!Boolean.TRUE.equals(gd.getBezahlt())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, NICHT_BEZAHLT);
        }
        gd.aendereGezahlt(betrag);
        repository.save(gd);
        return anzeige.eine(gd, sicht.darfGenehmigen());
    }

    /**
     * Alle Posten als bezahlt markieren (Recht „Genehmigte Rechnungen sehen“ oder „Rechnungen
     * genehmigen“), in einer Transaktion. Erst wird alles geprüft, dann geschrieben. Übersprungen werden
     * unbekannte und nicht sichtbare Rechnungen (mit nur „sehen“ auch nicht genehmigte) und alle, die
     * die {@link UeberweisungsPruefung} jetzt sperrt (schon bezahlt, inzwischen nicht mehr genehmigt,
     * Bankverbindung geändert …) – sie stehen dann weiter in den Offenen Posten. Ohne Genehmigungsrecht
     * höchstens der Rechnungsbetrag ({@link GezahltBetrag#pruefeHoechstensRechnung}).
     */
    @Transactional
    public SammelBezahltErgebnis bezahltSammel(SammelBezahltAnfrage anfrage, String token, Authentication auth) {
        RechnungsGenehmigungRecht.Sicht sicht = recht.pruefeSehenOderGenehmigen(token, auth);
        SammelAuswahl.pruefeAnzahl(anfrage == null ? null : anfrage.posten());
        LocalDate am = pruefeBezahltAm(anfrage.bezahltAm());
        for (SammelBezahltAnfrage.Posten posten : anfrage.posten()) {
            SammelAuswahl.pruefeId(posten == null ? null : posten.id());
            GezahltBetrag.pruefe(posten.gezahltBrutto(), GezahltBetrag.MELDUNG_JE_RECHNUNG);
        }
        Set<LieferantDokumentTyp> sichtbar = sichtbareTypen(token, auth);
        Map<Long, LieferantGeschaeftsdokument> geladen = repository
                .findAllById(new LinkedHashSet<>(anfrage.posten().stream().map(SammelBezahltAnfrage.Posten::id)
                        .toList()))
                .stream().filter(gd -> sicht.zeigt(gd) && istSichtbar(gd, sichtbar))
                .collect(Collectors.toMap(LieferantGeschaeftsdokument::getId, Function.identity(), (a, b) -> a));
        Map<Long, List<LieferantBankverbindung>> jeLieferant = bankverbindungen.fuer(geladen.values());
        Set<Long> zurueckgestellt = rueckstellung.fuer(geladen.values()).keySet();
        geladen.values().removeIf(gd -> UeberweisungsPruefung.pruefe(gd,
                BankverbindungenJeLieferant.aktiveFuer(jeLieferant, gd), zurueckgestellt.contains(gd.getId()))
                .sperrgrund() != null);
        for (SammelBezahltAnfrage.Posten posten : anfrage.posten()) {
            if (geladen.containsKey(posten.id())) {
                GezahltBetrag.pruefeHoechstensRechnung(posten.gezahltBrutto(), geladen.get(posten.id()), sicht);
            }
        }
        int anzahl = 0;
        for (SammelBezahltAnfrage.Posten posten : anfrage.posten()) {
            // Herausnehmen: Eine doppelte ID zählt nur einmal, danach ist die Rechnung schon bezahlt.
            LieferantGeschaeftsdokument gd = geladen.remove(posten.id());
            if (gd == null) {
                continue;
            }
            gd.bezahleVonHand(posten.gezahltBrutto().setScale(2), am);
            repository.save(gd);
            anzahl++;
        }
        return new SammelBezahltErgebnis(anzahl, anfrage.posten().size() - anzahl);
    }

    private static void pruefeKeineGutschrift(LieferantGeschaeftsdokument gd) {
        if (gd.istGutschrift()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, GUTSCHRIFT_OHNE_BETRAG);
        }
    }

    private LocalDate pruefeBezahltAm(LocalDate bezahltAm) {
        LocalDate heute = LocalDate.now(clock);
        if (bezahltAm == null || bezahltAm.isAfter(heute.plusDays(SammelAuswahl.MAX_TAGE_VORAUS))
                || bezahltAm.isBefore(heute.minusYears(1))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, BEZAHLT_AM_UNGUELTIG);
        }
        return bezahltAm;
    }

    private LieferantGeschaeftsdokument ladeSichtbar(Long id, RechnungsGenehmigungRecht.Sicht sicht, String token,
            Authentication auth) {
        LieferantGeschaeftsdokument gd = repository.findById(id).orElse(null);
        if (gd == null || !sicht.zeigt(gd) || !istSichtbar(gd, sichtbareTypen(token, auth))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Rechnung nicht gefunden.");
        }
        return gd;
    }

    private Set<LieferantDokumentTyp> sichtbareTypen(String token, Authentication auth) {
        return zugriffService.sichtbareTypen(token, auth).orElseGet(() -> EnumSet.noneOf(LieferantDokumentTyp.class));
    }

    public static boolean istSichtbar(LieferantGeschaeftsdokument gd, Set<LieferantDokumentTyp> sichtbar) {
        return gd.getDokument() != null && sichtbar.contains(gd.getDokument().getTyp());
    }
}
