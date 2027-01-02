package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.service.BelegSplitService;
import org.example.kalkulationsprogramm.service.KasseSaldoService;
import org.example.kalkulationsprogramm.service.KassenbuchGesperrtException;
import org.example.kalkulationsprogramm.service.KassenbuchSchreibschutz;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Bearbeiten eines Belegs: im Prüf-Dialog am PC ändern und prüfen, die Positionsauswahl Firma/Privat vom Handy
 * speichern und Fehlscans verwerfen. Festgeschriebene Belege ändern nur ihre Kontierung
 * ({@link FestgeschriebenerBeleg}), Bargeld kommt nie in einen abgeschlossenen Monat, und die Kasse fällt
 * nie unter den Mindestbestand. Jede echte Änderung steht im Beleg-Verlauf. Das Lieferanten-Dokument in der
 * Bestellkette zieht {@link BelegKette} in derselben Transaktion nach, die Zahlung an der Kundenrechnung
 * {@link Rechnungszahlung}, das PDF der Kundenquittung {@link ErzeugteQuittung}.
 */
@Service
@RequiredArgsConstructor
public class BelegBearbeitung {

    private static final int MAX_BEGRUENDUNG = 500;

    /** Arten, die das Prüf-Fenster wählen lässt. */
    private static final Set<String> WAEHLBARE_ARTEN = Set.of("RECHNUNG", "GUTSCHRIFT", "LIEFERSCHEIN", "ANGEBOT",
            "AUFTRAGSBESTAETIGUNG", "BELEG", "SONSTIG");

    private final BelegRepository belegRepository;
    private final LieferantenRepository lieferantenRepository;
    private final SachkontoRepository sachkontoRepository;
    private final BelegSplitService belegSplitService;
    private final KasseSaldoService kasseSaldoService;
    private final BelegAuditService auditService;
    private final KassenbuchSchreibschutz schreibschutz;
    private final BelegKette kette;
    private final BarausgabeKosten kosten;
    private final Rechnungszahlung rechnungszahlung;
    private final ErzeugteQuittung quittung;
    private final BelegAbfrage abfrage;
    private final BelegMapper mapper;

    /**
     * Übernimmt die gesendeten Felder (nicht gesendet = unverändert). Ein leerer Text entfernt Belegnummer,
     * Verwendungszweck oder Notiz, die ID 0 entfernt Lieferant oder Konto; eine leere Zahlungsart zählt als nicht
     * gesendet. Ungültige Art, Aufteilung oder Status lassen das Feld unverändert.
     *
     * <p>Die Zahlungsart entscheidet, ob der Beleg zur Kasse gehört ({@link Zahlungsregeln}); verlässt er sie, ist er
     * danach wieder ungeprüft. Erste Prüfung (Status → VALIDIERT) setzt „geprüft am/von“ und bekommt einen eigenen
     * Verlaufseintrag. Eine geprüfte Rechnung vom Lieferanten steht danach in der Bestellkette; was dort passiert
     * ist, sagt {@code uebernahme} in der Antwort, wo der Beleg jetzt steht, {@code platz}.
     *
     * <p>Liest die KI den Beleg noch, ist das Lesen damit beendet: Sonst überschriebe sie gleich, was hier
     * gespeichert wurde.
     *
     * @return der geänderte Beleg oder {@code null}, wenn es ihn nicht gibt
     * @throws IllegalArgumentException    Bargeld mit Datum in der Zukunft, ungültiger Zahlungsstatus, unbekannte Art, unbekannter Lieferant, Konto oder
     *                                     Zahlstand passen nicht zur Zahlungsart, Projekt oder Kostenstelle passen
     *                                     nicht zum Beleg (400)
     * @throws KassenbuchGesperrtException gesperrtes Feld am festgeschriebenen Beleg oder Bargeld in einem
     *                                     abgeschlossenen Monat (409)
     * @throws org.springframework.web.server.ResponseStatusException Sperre am Lieferanten-Dokument (409)
     */
    @Transactional
    public BelegDto.Response aendern(Long id, BelegDto.UpdateRequest req, Mitarbeiter validierer) {
        return aendere(id, req, validierer, false);
    }

    /**
     * Wie {@link #aendern} für „Dokumente scannen“ in der Handy-App: Dort gibt es auch Kassenbon und Werkstoffzeugnis.
     * Welche Art der Mitarbeiter wählen darf, hat {@code service/scan} vorher geprüft; dort endet auch das Lesen.
     */
    @Transactional
    public BelegDto.Response aendernAmHandy(Long id, BelegDto.UpdateRequest req, Mitarbeiter erfasser) {
        return aendere(id, req, erfasser, true);
    }

    private BelegDto.Response aendere(Long id, BelegDto.UpdateRequest req, Mitarbeiter validierer, boolean amHandy) {
        Beleg beleg = belegRepository.findByIdZumAendern(id).orElse(null);
        if (beleg == null) {
            return null;
        }
        Zahlungswahl zahlungswahl = Zahlungswahl.aus(req);
        Lieferanten lieferant = lieferantNachher(beleg, req);
        LieferantDokumentTyp art = artNachher(beleg, req, amHandy);
        BarausgabeKosten.Ziel kostenZiel = req.getKostenZuordnung() == null ? null
                : kosten.pruefe(req.getKostenZuordnung().projektId(), req.getKostenZuordnung().kostenstelleId());
        // Erst die Sperren prüfen, bevor irgendein Feld angefasst ist.
        if (beleg.istFestgeschrieben()) {
            FestgeschriebenerBeleg.pruefeNurKontierungGeaendert(beleg, req);
        }

        // Stand vor der Änderung für die Mindestbestand-Prüfung (Erstprüfung oder Änderung eines geprüften Belegs).
        BelegStatus alterStatus = beleg.getStatus();
        BelegKategorie alteKategorie = beleg.getBelegKategorie();
        BigDecimal alterBrutto = beleg.getBetragBrutto();
        LocalDate altesDatum = beleg.getBelegDatum();
        boolean kontoFehlteVorher = Zahlungsregeln.fehltKonto(beleg);
        KettenStand vorher = KettenStand.von(beleg);
        Rechnungszahlung.Stand zahlungVorher = Rechnungszahlung.Stand.von(beleg);
        ErzeugteQuittung.Stand quittungVorher = ErzeugteQuittung.Stand.von(beleg);
        BelegAenderungen aenderungen = new BelegAenderungen();

        if (!amHandy) {
            beendeErstesLesen(beleg);
        }
        uebernehmeArtUndStatus(beleg, req, validierer, aenderungen);
        uebernehmeBetraege(beleg, req, aenderungen);
        if (req.getNotiz() != null) {
            String notiz = leerAlsNull(req.getNotiz());
            aenderungen.merke("Notiz", beleg.getNotiz(), notiz);
            beleg.setNotiz(notiz);
        }
        uebernehmeKontierung(beleg, req, lieferant, art, aenderungen);
        if (zahlungswahl != null && !zahlungswahl.bezahlt()) {
            Zahlungsregeln.pruefeOffen(beleg);
        }
        Zahlungsregeln.pruefeKontoGewaehlt(beleg, kontoFehlteVorher);

        pruefeMonatOffen(alterStatus, alteKategorie, altesDatum, beleg);
        pruefeMindestbestand(alterStatus, alteKategorie, alterBrutto, beleg);
        belegRepository.save(beleg);

        BelegUebernahme uebernahme = kette.gleicheAb(beleg, vorher, zahlungswahl, aenderungen);
        if (kostenZiel != null) {
            // Nach der Kette: Aus der Prüfung kann gerade erst das Dokument entstanden sein, an dem die Kosten zählen.
            String zeile = kosten.ordneZu(beleg, kostenZiel, validierer);
            if (zeile != null) {
                aenderungen.vermerke(zeile);
            }
        }

        String zahlung = rechnungszahlung.gleicheAb(beleg, zahlungVorher, validierer);
        if (!zahlung.isEmpty()) {
            aenderungen.vermerke(zahlung);
        }

        if (quittung.erneuere(beleg, quittungVorher, validierer)) {
            aenderungen.vermerke("Quittung mit den neuen Angaben neu erstellt");
        }

        boolean wurdeGeprueft = alterStatus != BelegStatus.VALIDIERT && beleg.getStatus() == BelegStatus.VALIDIERT;
        if (!aenderungen.leer()) {
            auditService.protokolliereAenderung(beleg, validierer, aenderungen.text(), null);
        }
        if (wurdeGeprueft) {
            auditService.protokolliereValidierung(beleg, validierer, null);
        }
        BelegDto.Response antwort = mapper.toDto(beleg);
        antwort.setUebernahme(uebernahme != null ? uebernahme.name() : null);
        return antwort;
    }

    /**
     * Speichert die Positionsauswahl Firma/Privat vom Handy (vollständige Ist-Auswahl) und rechnet die
     * Firmen-Summen neu. Steht der Beleg schon in der Bestellkette, läuft der neue Firmenanteil dorthin weiter. Am
     * Handy nur am eigenen Beleg und nur, solange das Büro ihn nicht geprüft hat (sonst 409).
     */
    @Transactional
    public BelegDto.Response setzePositionsAuswahl(Long belegId, List<Long> firmaPositionIds) {
        boolean amHandy = MobilePrincipal.current() != null;
        if (amHandy) {
            // Vor jeder Änderung prüfen; der PC behält seine Abteilungsrechte.
            abfrage.sichtbarerBeleg(belegId);
        }
        Set<Long> ids = firmaPositionIds == null ? Set.of() : Set.copyOf(firmaPositionIds);
        Beleg gesperrt = belegRepository.findByIdZumAendern(belegId).orElse(null);
        if (amHandy && gesperrt != null && gesperrt.getStatus() != BelegStatus.NEU) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Das Büro hat diesen Beleg schon bearbeitet. Du kannst ihn nicht mehr ändern.");
        }
        KettenStand vorher = gesperrt == null ? null : KettenStand.von(gesperrt);
        Beleg beleg = belegSplitService.aktualisiereAuswahl(belegId, ids);
        if (vorher != null) {
            BelegAenderungen aenderungen = new BelegAenderungen();
            kette.gleicheAb(beleg, vorher, null, aenderungen);
            if (!aenderungen.leer()) {
                auditService.protokolliereAenderung(beleg, null, aenderungen.text(), null);
            }
        }
        return mapper.toDto(beleg);
    }

    /**
     * Verwirft einen Beleg (Schrott, Duplikat, Fehlscan) – nur solange er nicht festgeschrieben ist. Die Datei bleibt
     * liegen; ein Steuerprüfer darf auch sehen, was aussortiert wurde. Aus der Bestellkette verschwindet er,
     * und eine damit bar bezahlte Kundenrechnung ist wieder offen.
     *
     * @param grund ohne Begründung steht „keine Begründung angegeben“ im Verlauf
     * @return {@code false}, wenn es den Beleg nicht gibt
     * @throws KassenbuchGesperrtException bei festgeschriebenem Beleg (dann stornieren, 409)
     * @throws IllegalArgumentException    bei mehr als 500 Zeichen Begründung (400)
     * @throws org.springframework.web.server.ResponseStatusException wenn die Rechnung schon genehmigt oder zugeordnet
     *                                     ist (409)
     */
    @Transactional
    public boolean verwerfen(Long id, String grund, Mitarbeiter bearbeiter) {
        Beleg beleg = belegRepository.findByIdZumAendern(id).orElse(null);
        if (beleg == null) {
            return false;
        }
        if (beleg.istFestgeschrieben()) {
            throw new KassenbuchGesperrtException(
                    "Dieser Beleg ist festgeschrieben und kann nicht mehr verworfen werden.",
                    "Storniere ihn stattdessen – die Buchung bleibt dann sichtbar, "
                            + "wird aber durch eine Gegenbuchung aufgehoben.");
        }
        if (beleg.getStatus() == BelegStatus.VERWORFEN) {
            return true; // schon verworfen – kein zweiter Verlaufseintrag
        }
        String begruendung = (grund == null || grund.isBlank())
                ? "Beleg verworfen (keine Begründung angegeben)"
                : grund.trim();
        if (begruendung.length() > MAX_BEGRUENDUNG) {
            throw new IllegalArgumentException("Begründung zu lang (max. 500 Zeichen)");
        }
        KettenStand vorher = KettenStand.von(beleg);
        Rechnungszahlung.Stand zahlungVorher = Rechnungszahlung.Stand.von(beleg);
        beleg.setStatus(BelegStatus.VERWORFEN);
        beendeErstesLesen(beleg);
        belegRepository.save(beleg);
        kette.gleicheAb(beleg, vorher, null, new BelegAenderungen());
        String zahlung = rechnungszahlung.gleicheAb(beleg, zahlungVorher, bearbeiter);
        auditService.protokolliereVerwerfen(beleg, bearbeiter, (begruendung + " " + zahlung).trim(), null);
        return true;
    }

    /**
     * Ab jetzt zählt, was der Mensch gespeichert hat; die KI fängt nicht mehr an oder verwirft ihr Ergebnis. Liest sie
     * nur die Posten eines geteilten Bons nach ({@code kiGestartetAm}), darf sie das zu Ende bringen: Dabei ändert
     * sie keine Angaben.
     */
    private static void beendeErstesLesen(Beleg beleg) {
        if (beleg.getKiGestartetAm() == null && beleg.getKiAnalyseStatus() != null
                && beleg.getKiAnalyseStatus().istOffen()) {
            beleg.setKiAnalyseStatus(BelegKiAnalyseStatus.DONE);
            beleg.setKiFehlerText(null);
        }
    }

    private void uebernehmeArtUndStatus(Beleg beleg, BelegDto.UpdateRequest req, Mitarbeiter validierer,
                                        BelegAenderungen aenderungen) {
        boolean warBar = BelegPlatz.istBar(beleg);
        BelegKategorie kategorie = Zahlungsregeln.zahlungsartEntscheidet(req)
                ? Zahlungsregeln.kategorie(beleg, req.getZahlungsart())
                : alsEnum(BelegKategorie.class, req.getBelegKategorie());
        if (kategorie != null) {
            Zahlungsregeln.pruefeEinnahmeBleibtBar(beleg, kategorie);
            aenderungen.merke("Art der Buchung", beleg.getBelegKategorie(), kategorie);
            beleg.setBelegKategorie(kategorie);
        }
        BelegAufteilungsModus modus = alsEnum(BelegAufteilungsModus.class, req.getAufteilungsModus());
        if (modus != null) {
            BelegAufteilungsModus alt = beleg.getAufteilungsModus();
            aenderungen.merke("Aufteilung Firma/Privat", alt, modus);
            beleg.setAufteilungsModus(modus);
            // Bei Wechsel die Firmen-Summen neu rechnen (VOLLSTAENDIG leert sie).
            if (alt != modus) {
                belegSplitService.recomputeFirmaSummen(beleg);
            }
        }
        BelegStatus neuerStatus = alsEnum(BelegStatus.class, req.getStatus());
        if (neuerStatus != null) {
            boolean wechselAufValidiert = beleg.getStatus() != BelegStatus.VALIDIERT
                    && neuerStatus == BelegStatus.VALIDIERT;
            aenderungen.merke("Status", beleg.getStatus(), neuerStatus);
            beleg.setStatus(neuerStatus);
            if (neuerStatus != BelegStatus.VERWORFEN) {
                beleg.setScanAblehnung(null); // wieder angenommen
            }
            if (wechselAufValidiert) {
                beleg.setValidiertAm(LocalDateTime.now());
                beleg.setValidiertVon(validierer);
            }
        }
        if (warBar && !BelegPlatz.istBar(beleg) && beleg.getStatus() != BelegStatus.VERWORFEN) {
            // Unter „Belege“ schaut noch einmal jemand drauf: Dort gelten andere Fragen als in der Kasse.
            beleg.setStatus(BelegStatus.NEU);
            beleg.setValidiertAm(null);
            beleg.setValidiertVon(null);
            aenderungen.vermerke("Nicht mehr bar: aus der Kasse genommen, wartet unter Belege auf die Prüfung");
        }
    }

    private static void uebernehmeBetraege(Beleg beleg, BelegDto.UpdateRequest req, BelegAenderungen aenderungen) {
        if (req.getBelegDatum() != null) {
            aenderungen.merke("Datum", beleg.getBelegDatum(), req.getBelegDatum());
            beleg.setBelegDatum(req.getBelegDatum());
        }
        if (req.getBelegNummer() != null) {
            String nummer = leerAlsNull(req.getBelegNummer());
            aenderungen.merke("Belegnummer", beleg.getBelegNummer(), nummer);
            beleg.setBelegNummer(nummer);
        }
        if (req.getBeschreibung() != null) {
            String beschreibung = leerAlsNull(req.getBeschreibung());
            aenderungen.merke("Verwendungszweck", beleg.getBeschreibung(), beschreibung);
            beleg.setBeschreibung(beschreibung);
        }
        Belegbetraege.uebernimm(beleg, req, aenderungen);
        if (Zahlungsregeln.zahlungsartEntscheidet(req)) {
            aenderungen.merke("Zahlungsart", beleg.getZahlungsart(), req.getZahlungsart());
            beleg.setZahlungsart(req.getZahlungsart());
        }
    }

    private void uebernehmeKontierung(Beleg beleg, BelegDto.UpdateRequest req, Lieferanten lieferant,
                                      LieferantDokumentTyp art, BelegAenderungen aenderungen) {
        aenderungen.merke("Lieferant", beleg.getLieferant() != null ? beleg.getLieferant().getId() : null,
                lieferant != null ? lieferant.getId() : null);
        beleg.setLieferant(lieferant);
        aenderungen.merke("Art des Belegs", beleg.getDokumentTyp(), art);
        beleg.setDokumentTyp(art);
        if (req.getSachkontoId() != null) {
            Zahlungsregeln.pruefeKontoErlaubt(beleg, req.getSachkontoId());
            Sachkonto sk = req.getSachkontoId() <= 0 ? null : sachkontoRepository.findById(req.getSachkontoId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Dieses Konto gibt es nicht mehr. Wähl es neu aus."));
            aenderungen.merke("Sachkonto",
                    beleg.getSachkonto() != null ? beleg.getSachkonto().getNummer() : null,
                    sk != null ? sk.getNummer() : null);
            beleg.setSachkonto(sk);
        }
    }

    /** Ein leeres Feld heißt „entfernen“; gespeichert wird dann kein Wert statt eines leeren Texts. */
    private static String leerAlsNull(String text) {
        return text.isBlank() ? null : text;
    }

    /** Lieferant nach dem Speichern: nicht gesendet = wie bisher, 0 oder negativ = keiner. */
    private Lieferanten lieferantNachher(Beleg beleg, BelegDto.UpdateRequest req) {
        if (req.getLieferantId() == null) {
            return beleg.getLieferant();
        }
        if (req.getLieferantId() <= 0) {
            return null;
        }
        return lieferantenRepository.findById(req.getLieferantId()).orElseThrow(() -> new IllegalArgumentException(
                "Diesen Lieferanten gibt es nicht mehr. Bitte wähle ihn neu aus."));
    }

    /** Art nach dem Speichern: nicht gesendet = wie bisher. An festgeschriebenen Belegen ist sie gesperrt. */
    private static LieferantDokumentTyp artNachher(Beleg beleg, BelegDto.UpdateRequest req, boolean jedeArt) {
        LieferantDokumentTyp bisher = beleg.getDokumentTyp();
        String gesendet = req.getDokumentTyp();
        if (gesendet == null || bisher != null && bisher.name().equals(gesendet)) {
            return bisher;
        }
        if (!jedeArt && !WAEHLBARE_ARTEN.contains(gesendet)) {
            throw new IllegalArgumentException("Diese Art gibt es nicht. Bitte wähle sie neu aus.");
        }
        return LieferantDokumentTyp.valueOf(gesendet);
    }

    /**
     * Bargeld kommt nicht mehr in einen abgeschlossenen Monat, sein Bestand steht fest: weder beim Prüfen noch durch
     * den Wechsel auf bar oder ein neues Datum. Ein Tag in der Zukunft geht dabei auch nicht. Alles andere darf nachkommen (die Rechnung vom November im Dezember),
     * der nächste Abschluss nimmt es mit ({@code BelegRepository.findFestzuschreibendeImZeitraum}).
     */
    private void pruefeMonatOffen(BelegStatus alterStatus, BelegKategorie alteKategorie, LocalDate altesDatum,
                                  Beleg beleg) {
        if (!BelegPlatz.istBar(beleg)) {
            return;
        }
        boolean warBar = alteKategorie != null && alteKategorie.istKassenBewegung();
        boolean wirdGeprueft = alterStatus != BelegStatus.VALIDIERT && beleg.getStatus() == BelegStatus.VALIDIERT;
        if (!warBar || wirdGeprueft || !Objects.equals(altesDatum, beleg.getBelegDatum())) {
            schreibschutz.assertBuchbar(beleg.getBelegDatum());
        }
    }

    /**
     * Die Kasse darf nach der Änderung nicht unter den Mindestbestand fallen. Belege im Status NEU zählen erst beim
     * Prüfen ins Kassenbuch. Verlässt eine geprüfte Einnahme die Kasse, fehlt ihr Geld dort und wird ebenso geprüft.
     */
    private void pruefeMindestbestand(BelegStatus alterStatus, BelegKategorie alteKategorie, BigDecimal alterBrutto,
                                      Beleg beleg) {
        boolean warGeprueft = alterStatus == BelegStatus.VALIDIERT;
        boolean zaehltJetzt = beleg.getStatus() == BelegStatus.VALIDIERT && BelegPlatz.istBar(beleg);
        boolean einnahmeFaelltWeg = warGeprueft && !zaehltJetzt
                && (alteKategorie == BelegKategorie.KASSE_EINNAHME || alteKategorie == BelegKategorie.PRIVATEINLAGE);
        if (!zaehltJetzt && !einnahmeFaelltWeg) {
            return;
        }
        BigDecimal projiziert = kasseSaldoService.projiziereSaldo(
                warGeprueft ? alteKategorie : null, warGeprueft ? alterBrutto : null,
                zaehltJetzt ? beleg.getBelegKategorie() : null, zaehltJetzt ? beleg.getBetragBrutto() : null);
        kasseSaldoService.assertSaldoMindestensMindestbestand(projiziert);
    }

    /** Wert eines Enums oder {@code null} bei fehlendem oder ungültigem Text. */
    private static <E extends Enum<E>> E alsEnum(Class<E> typ, String wert) {
        if (wert == null) {
            return null;
        }
        try {
            return Enum.valueOf(typ, wert);
        } catch (IllegalArgumentException ungueltig) {
            return null;
        }
    }
}
