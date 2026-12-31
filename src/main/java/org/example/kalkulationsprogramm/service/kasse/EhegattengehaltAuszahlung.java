package org.example.kalkulationsprogramm.service.kasse;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.EhegattengehaltZahlung;
import org.example.kalkulationsprogramm.domain.EhegattengehaltZahlweg;
import org.example.kalkulationsprogramm.domain.KasseEinstellung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.EhegattengehaltDto;
import org.example.kalkulationsprogramm.dto.EhegattengehaltDto.FehlbetragQuelle;
import org.example.kalkulationsprogramm.dto.KassenbuchungDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.EhegattengehaltZahlungRepository;
import org.example.kalkulationsprogramm.repository.KasseEinstellungRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.service.KasseSaldoService;
import org.example.kalkulationsprogramm.service.KassenbuchSchreibschutz;
import org.example.kalkulationsprogramm.service.KassenbuchungService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/**
 * Zahlt das Ehegattengehalt eines Monats aus: bar übergeben (Lohnbuchung mit Quittung im Kassenbuch) oder überwiesen
 * (nur vermerkt). Betrag und Name kommen immer vom Mitarbeiter, nie aus der Anfrage. Gebucht wird nur, was jemand
 * hier bestätigt, mit dem Tag, an dem das Geld wirklich übergeben wurde.
 *
 * <p>Jeder Monat geht genau einmal: Die Einstellungszeile ist gesperrt, solange eine Auszahlung läuft, und der Monat
 * ist in der Tabelle eindeutig.
 */
@Service
@RequiredArgsConstructor
public class EhegattengehaltAuszahlung {

    private static final DateTimeFormatter MONAT = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.GERMAN);

    private final KasseEinstellungRepository einstellungen;
    private final EhegattengehaltZahlungRepository zahlungen;
    private final EhegattengehaltFaelligkeit faelligkeit;
    private final EhegattengehaltKonfiguration konfiguration;
    private final KasseSaldoService saldo;
    private final KassenbuchSchreibschutz schreibschutz;
    private final KassenbuchungService kassenbuchungen;
    private final LohnquittungAnhang lohnquittung;
    private final SachkontoRepository sachkonten;
    private final BelegRepository belege;
    private final BelegAuditService auditService;
    private final BelegMapper mapper;
    private final Clock clock;

    /**
     * Bucht das übergebene Bargeld. Reicht die Kasse nicht bis zum Mindestbestand, wird zuerst genau der Fehlbetrag
     * eingelegt oder von der Bank geholt.
     *
     * @throws UngueltigeEingabeException Datum in der Zukunft, Monat nicht fällig oder Einstellung unvollständig (400)
     * @throws KassengeldFehltException   Geld fehlt und keine Quelle gewählt (409)
     * @throws ResponseStatusException    Monat schon erledigt (409)
     * @throws org.example.kalkulationsprogramm.service.KassenbuchGesperrtException Monat des Datums abgeschlossen (409)
     */
    @Transactional
    public EhegattengehaltDto.Uebergeben uebergib(EhegattengehaltDto.Uebergabe anfrage, Mitarbeiter ersteller) {
        KasseEinstellung einstellung = einstellungZumAendern();
        YearMonth monat = faelligerMonat(einstellung, anfrage.monat(), anfrage.datum());
        EhegattengehaltKonfiguration.Pruefung pruefung = konfiguration.pruefe(einstellung, monat);
        if (!pruefung.kannBuchen()) {
            throw new UngueltigeEingabeException(EhegattengehaltKonfiguration.text(pruefung));
        }
        schreibschutz.assertMonatOffen(anfrage.datum());

        Beleg ausgleich = gleicheAus(fehlbetrag(pruefung.betrag()), anfrage, ersteller);
        Beleg lohn = bucheLohn(pruefung, monat, anfrage.datum(), ersteller);
        vermerke(monat, EhegattengehaltZahlweg.BAR, anfrage.datum(), pruefung.betrag(), lohn, ersteller);
        return new EhegattengehaltDto.Uebergeben(mapper.toDto(lohn),
                ausgleich == null ? null : mapper.toDto(ausgleich), saldo.berechneAktuellenSaldo());
    }

    /**
     * Vermerkt, dass der Monat überwiesen ist. Das Kassenbuch ändert sich nicht.
     *
     * @throws UngueltigeEingabeException Datum in der Zukunft oder Monat nicht fällig (400)
     * @throws ResponseStatusException    Monat schon erledigt (409)
     */
    @Transactional
    public EhegattengehaltDto.Ueberweisung ueberwiesen(EhegattengehaltDto.Ueberweisung anfrage, Mitarbeiter ersteller) {
        KasseEinstellung einstellung = einstellungZumAendern();
        YearMonth monat = faelligerMonat(einstellung, anfrage.monat(), anfrage.datum());
        vermerke(monat, EhegattengehaltZahlweg.UEBERWEISUNG, anfrage.datum(),
                konfiguration.pruefe(einstellung, monat).betrag(), null, ersteller);
        return new EhegattengehaltDto.Ueberweisung(monat.toString(), anfrage.datum());
    }

    /** Was nach der Auszahlung bis zum Mindestbestand fehlt; 0, wenn das Geld reicht. */
    public BigDecimal fehlbetrag(BigDecimal betrag) {
        return saldo.getMindestbestand().add(betrag).subtract(saldo.berechneAktuellenSaldo()).max(BigDecimal.ZERO);
    }

    private KasseEinstellung einstellungZumAendern() {
        return einstellungen.findSingletonZumAendern().filter(KasseEinstellung::isEhegattengehaltAktiv)
                .orElseThrow(() -> new UngueltigeEingabeException(
                        "Das Ehegattengehalt ist in den Kassen-Einstellungen ausgeschaltet."));
    }

    private YearMonth faelligerMonat(KasseEinstellung einstellung, String text, LocalDate datum) {
        YearMonth monat = monat(text);
        if (datum == null) {
            throw new UngueltigeEingabeException("Trag ein, wann das Geld geflossen ist.");
        }
        if (datum.isAfter(LocalDate.now(clock))) {
            throw new UngueltigeEingabeException("Das Datum liegt in der Zukunft. Trag den Tag ein, an dem das Geld "
                    + "wirklich geflossen ist.");
        }
        if (faelligkeit.istErledigt(monat)) {
            throw schonErledigt(monat);
        }
        if (!faelligkeit.offeneMonate(einstellung).contains(monat)) {
            throw new UngueltigeEingabeException("Das Ehegattengehalt für " + monat.format(MONAT)
                    + " ist nicht fällig.");
        }
        return monat;
    }

    private static YearMonth monat(String text) {
        try {
            return YearMonth.parse(text == null ? "" : text);
        } catch (DateTimeParseException e) {
            throw new UngueltigeEingabeException("Wähl den Monat aus, für den das Gehalt ist.");
        }
    }

    private static ResponseStatusException schonErledigt(YearMonth monat) {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "Das Ehegattengehalt für " + monat.format(MONAT) + " ist schon erledigt.");
    }

    private Beleg gleicheAus(BigDecimal fehlbetrag, EhegattengehaltDto.Uebergabe anfrage, Mitarbeiter ersteller) {
        if (fehlbetrag.signum() == 0) {
            return null;
        }
        if (anfrage.fehlbetragQuelle() == null) {
            throw new KassengeldFehltException(fehlbetrag);
        }
        KassenbuchungDto.CreateRequest buchung = new KassenbuchungDto.CreateRequest();
        buchung.setArt((anfrage.fehlbetragQuelle() == FehlbetragQuelle.VON_DER_BANK
                ? KassenbuchungDto.Art.VON_BANK_GEHOLT : KassenbuchungDto.Art.EIGENES_GELD_EINGELEGT).name());
        buchung.setBetragBrutto(fehlbetrag);
        buchung.setBelegDatum(anfrage.datum());
        buchung.setBeschreibung(anfrage.fehlbetragQuelle() == FehlbetragQuelle.VON_DER_BANK
                ? "Geld von der Bank geholt für das Ehegattengehalt" : "Eigenes Geld eingelegt für das Ehegattengehalt");
        return kassenbuchungen.buche(buchung, null, ersteller);
    }

    private Beleg bucheLohn(EhegattengehaltKonfiguration.Pruefung pruefung, YearMonth monat, LocalDate datum,
                            Mitarbeiter ersteller) {
        String name = EhegattengehaltKonfiguration.name(pruefung.person());
        LocalDateTime jetzt = LocalDateTime.now(clock);
        Beleg lohn = new Beleg();
        lohn.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
        lohn.setStatus(BelegStatus.VALIDIERT);
        lohn.setKiAnalyseStatus(BelegKiAnalyseStatus.DONE);
        lohn.setIstUmbuchung(true);
        lohn.setBelegDatum(datum);
        lohn.setBetragBrutto(pruefung.betrag());
        lohn.setZahlungsart("Bar");
        lohn.setGegenpartei(name.length() > 120 ? name.substring(0, 120) : name);
        lohn.setBeschreibung("Lohn " + monat.format(MONAT) + " " + name);
        lohn.setSachkonto(sachkonten.findByNummer(EhegattengehaltKonfiguration.LOHN_SACHKONTO_NUMMER).orElseThrow());
        lohn.setUploadDatum(jetzt);
        lohn.setUploadedBy(ersteller);
        lohn.setValidiertAm(jetzt);
        lohn.setValidiertVon(ersteller);
        lohnquittung.haengeAn(lohn, monat, name, ersteller);
        saldo.assertSaldoMindestensMindestbestand(saldo.projiziereSaldo(null, null, BelegKategorie.KASSE_AUSGABE,
                pruefung.betrag()));
        Beleg gespeichert = belege.save(lohn);
        auditService.protokolliereErfassung(gespeichert, ersteller, null);
        return gespeichert;
    }

    /** Nach einem Storno gibt es die Zeile schon, dann zeigt sie ab jetzt auf die neue Zahlung. */
    private void vermerke(YearMonth monat, EhegattengehaltZahlweg zahlweg, LocalDate datum, BigDecimal betrag,
                          Beleg beleg, Mitarbeiter ersteller) {
        EhegattengehaltZahlung zahlung = zahlungen.findByMonat(monat.toString()).orElseGet(EhegattengehaltZahlung::new);
        zahlung.setMonat(monat.toString());
        zahlung.setZahlweg(zahlweg);
        zahlung.setDatum(datum);
        zahlung.setBetrag(betrag);
        zahlung.setBeleg(beleg);
        zahlung.setErfasstVon(ersteller);
        zahlung.setErfasstAm(LocalDateTime.now(clock));
        try {
            zahlungen.saveAndFlush(zahlung);
        } catch (DataIntegrityViolationException e) {
            throw schonErledigt(monat);
        }
    }
}
