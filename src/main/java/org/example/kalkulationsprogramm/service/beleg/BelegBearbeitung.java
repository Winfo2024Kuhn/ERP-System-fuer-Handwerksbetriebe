package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.service.BelegSplitService;
import org.example.kalkulationsprogramm.service.BelegZuordnungService;
import org.example.kalkulationsprogramm.service.KasseSaldoService;
import org.example.kalkulationsprogramm.service.KassenbuchGesperrtException;
import org.example.kalkulationsprogramm.service.KassenbuchSchreibschutz;
import org.example.kalkulationsprogramm.util.MwstSatz;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * Bearbeiten eines Belegs: im Prüf-Dialog am PC ändern und prüfen, die Positionsauswahl Firma/Privat vom Handy
 * speichern und Fehlscans verwerfen. Festgeschriebene Belege ändern nur ihre Kontierung
 * ({@link FestgeschriebenerBeleg}), ein offener Beleg wandert nie in einen abgeschlossenen Monat, und die Kasse fällt
 * nie unter den Mindestbestand. Jede echte Änderung steht im Beleg-Verlauf.
 */
@Service
@RequiredArgsConstructor
public class BelegBearbeitung {

    private static final int MAX_BEGRUENDUNG = 500;

    private final BelegRepository belegRepository;
    private final LieferantenRepository lieferantenRepository;
    private final SachkontoRepository sachkontoRepository;
    private final KostenstelleRepository kostenstelleRepository;
    private final LieferantDokumentRepository lieferantDokumentRepository;
    private final BelegZuordnungService zuordnungService;
    private final BelegSplitService belegSplitService;
    private final KasseSaldoService kasseSaldoService;
    private final BelegAuditService auditService;
    private final KassenbuchSchreibschutz schreibschutz;
    private final BelegKostenstellenAufteilung kostenstellenAufteilung;
    private final BelegAbfrage abfrage;
    private final BelegMapper mapper;

    /**
     * Übernimmt die gesendeten Felder (nicht gesendet = unverändert). Ungültige Art, Aufteilung oder Status lassen
     * das Feld unverändert. Erste Prüfung (Status → VALIDIERT) setzt „geprüft am/von“ und bekommt einen eigenen
     * Verlaufseintrag.
     *
     * @return der geänderte Beleg oder {@code null}, wenn es ihn nicht gibt
     * @throws IllegalArgumentException    ungültiger Zahlungsstatus, Kostenstelle an einem Kassenvorgang, ungültige
     *                                     Aufteilung (400)
     * @throws KassenbuchGesperrtException gesperrtes Feld am festgeschriebenen Beleg oder abgeschlossener Monat (409)
     */
    @Transactional
    public BelegDto.Response aendern(Long id, BelegDto.UpdateRequest req, Mitarbeiter validierer) {
        Beleg beleg = belegRepository.findById(id).orElse(null);
        if (beleg == null) {
            return null;
        }
        if (req.getZahlungsstatus() != null && !Set.of("BEZAHLT", "OFFEN").contains(req.getZahlungsstatus())) {
            throw new IllegalArgumentException("Zahlungsstatus muss BEZAHLT oder OFFEN sein.");
        }
        // Erst die Sperren prüfen, bevor irgendein Feld angefasst ist.
        if (beleg.istFestgeschrieben()) {
            FestgeschriebenerBeleg.pruefeNurKontierungGeaendert(beleg, req);
        }
        // Ein offener Beleg darf nicht in einen abgeschlossenen Monat: Er würde nie festgeschrieben und nummeriert.
        if (req.getBelegDatum() != null && !req.getBelegDatum().equals(beleg.getBelegDatum())) {
            schreibschutz.assertMonatOffen(req.getBelegDatum());
        }

        // Stand vor der Änderung für die Mindestbestand-Prüfung (Erstprüfung oder Änderung eines geprüften Belegs).
        BelegStatus alterStatus = beleg.getStatus();
        BelegKategorie alteKategorie = beleg.getBelegKategorie();
        BigDecimal alterBrutto = beleg.getBetragBrutto();
        BelegAenderungen aenderungen = new BelegAenderungen();

        uebernehmeArtUndStatus(beleg, req, validierer, aenderungen);
        uebernehmeBetraege(beleg, req, aenderungen);
        uebernehmeZahlungsstatus(id, req, aenderungen);
        if (req.getNotiz() != null) {
            aenderungen.merke("Notiz", beleg.getNotiz(), req.getNotiz());
            beleg.setNotiz(req.getNotiz());
        }
        uebernehmeKontierung(beleg, req, aenderungen);
        if (!beleg.istKostenrelevant()
                && ((req.getKostenstelleId() != null && req.getKostenstelleId() > 0)
                || (req.getKostenstellenSplits() != null && !req.getKostenstellenSplits().isEmpty()))) {
            throw new IllegalArgumentException("Dieser Kassenvorgang kann keiner Kostenstelle zugeordnet werden");
        }

        pruefeMindestbestand(alterStatus, alteKategorie, alterBrutto, beleg);
        belegRepository.save(beleg);

        // Aufteilung nur, wenn gesendet: null = unverändert, leere Liste = alle Anteile löschen.
        if (req.getKostenstellenSplits() != null) {
            kostenstellenAufteilung.ersetze(beleg, req.getKostenstellenSplits());
            aenderungen.vermerke("Kostenstellen-Aufteilung neu gesetzt");
        }

        boolean wurdeGeprueft = alterStatus != BelegStatus.VALIDIERT && beleg.getStatus() == BelegStatus.VALIDIERT;
        if (!aenderungen.leer()) {
            auditService.protokolliereAenderung(beleg, validierer, aenderungen.text(), null);
        }
        if (wurdeGeprueft) {
            auditService.protokolliereValidierung(beleg, validierer, null);
        }
        return mapper.toDto(beleg);
    }

    /**
     * Speichert die Positionsauswahl Firma/Privat vom Handy (vollständige Ist-Auswahl) und rechnet die
     * Firmen-Summen neu. Am Handy nur am eigenen Beleg.
     */
    @Transactional
    public BelegDto.Response setzePositionsAuswahl(Long belegId, List<Long> firmaPositionIds) {
        if (MobilePrincipal.current() != null) {
            // Vor jeder Änderung prüfen; der PC behält seine Abteilungsrechte.
            abfrage.sichtbarerBeleg(belegId);
        }
        Set<Long> ids = firmaPositionIds == null ? Set.of() : Set.copyOf(firmaPositionIds);
        return mapper.toDto(belegSplitService.aktualisiereAuswahl(belegId, ids));
    }

    /**
     * Verwirft einen Beleg (Schrott, Duplikat, Fehlscan) – nur solange er nicht festgeschrieben ist. Die Datei bleibt
     * liegen; ein Steuerprüfer darf auch sehen, was aussortiert wurde.
     *
     * @param grund ohne Begründung steht „keine Begründung angegeben“ im Verlauf
     * @return {@code false}, wenn es den Beleg nicht gibt
     * @throws KassenbuchGesperrtException bei festgeschriebenem Beleg (dann stornieren, 409)
     * @throws IllegalArgumentException    bei mehr als 500 Zeichen Begründung (400)
     */
    @Transactional
    public boolean verwerfen(Long id, String grund, Mitarbeiter bearbeiter) {
        Beleg beleg = belegRepository.findById(id).orElse(null);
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
        beleg.setStatus(BelegStatus.VERWORFEN);
        belegRepository.save(beleg);
        auditService.protokolliereVerwerfen(beleg, bearbeiter, begruendung, null);
        return true;
    }

    private void uebernehmeArtUndStatus(Beleg beleg, BelegDto.UpdateRequest req, Mitarbeiter validierer,
                                        BelegAenderungen aenderungen) {
        BelegKategorie kategorie = alsEnum(BelegKategorie.class, req.getBelegKategorie());
        if (kategorie != null) {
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
            if (wechselAufValidiert) {
                beleg.setValidiertAm(LocalDateTime.now());
                beleg.setValidiertVon(validierer);
            }
        }
    }

    private static void uebernehmeBetraege(Beleg beleg, BelegDto.UpdateRequest req, BelegAenderungen aenderungen) {
        if (req.getBelegDatum() != null) {
            aenderungen.merke("Datum", beleg.getBelegDatum(), req.getBelegDatum());
            beleg.setBelegDatum(req.getBelegDatum());
        }
        if (req.getBelegNummer() != null) {
            aenderungen.merke("Belegnummer", beleg.getBelegNummer(), req.getBelegNummer());
            beleg.setBelegNummer(req.getBelegNummer());
        }
        if (req.getBeschreibung() != null) {
            aenderungen.merke("Verwendungszweck", beleg.getBeschreibung(), req.getBeschreibung());
            beleg.setBeschreibung(req.getBeschreibung());
        }
        if (req.getBetragNetto() != null) {
            aenderungen.merke("Netto", beleg.getBetragNetto(), req.getBetragNetto());
            beleg.setBetragNetto(req.getBetragNetto());
        }
        if (req.getBetragBrutto() != null) {
            aenderungen.merke("Brutto", beleg.getBetragBrutto(), req.getBetragBrutto());
            beleg.setBetragBrutto(req.getBetragBrutto());
        }
        if (req.getMwstSatz() != null) {
            // Ein alter Dialog schickt noch 0,19. Festgeschriebene Altbelege behalten ihren Satz genau so, wie er ist.
            BigDecimal satz = beleg.istFestgeschrieben() ? req.getMwstSatz() : MwstSatz.alsProzent(req.getMwstSatz());
            aenderungen.merke("MwSt-Satz", beleg.getMwstSatz(), satz);
            beleg.setMwstSatz(satz);
        }
        if (req.getZahlungsart() != null) {
            aenderungen.merke("Zahlungsart", beleg.getZahlungsart(), req.getZahlungsart());
            beleg.setZahlungsart(req.getZahlungsart());
        }
    }

    /**
     * Die Entscheidung im Prüf-Dialog überschreibt, was KI oder Lieferanten-Vorauskasse an der verknüpften
     * Eingangsrechnung gesetzt haben. Haken raus setzt auch „bereits gezahlt“ zurück.
     */
    private void uebernehmeZahlungsstatus(Long id, BelegDto.UpdateRequest req, BelegAenderungen aenderungen) {
        if (req.getZahlungsstatus() == null) {
            return;
        }
        lieferantDokumentRepository.findByBelegId(id)
                .map(d -> d.getGeschaeftsdaten())
                .ifPresent(rechnung -> {
                    boolean bezahlt = "BEZAHLT".equals(req.getZahlungsstatus());
                    LocalDate bezahltAm = bezahlt
                            ? (req.getBezahltAm() != null ? req.getBezahltAm() : LocalDate.now())
                            : null;
                    aenderungen.merke("Bezahlt", rechnung.getBezahlt(), bezahlt);
                    aenderungen.merke("Bezahlt am", rechnung.getBezahltAm(), bezahltAm);
                    if (!bezahlt) {
                        aenderungen.merke("Bereits gezahlt (KI)", rechnung.getBereitsGezahlt(), false);
                    }
                    rechnung.setzeBezahltVonHand(bezahlt);
                    rechnung.setBezahltAm(bezahltAm);
                    // Beide Entitäten sind verwaltet; JPA schreibt die Geschäftsdaten beim Commit.
                });
    }

    private void uebernehmeKontierung(Beleg beleg, BelegDto.UpdateRequest req, BelegAenderungen aenderungen) {
        if (req.getLieferantId() != null) {
            Lieferanten l = lieferantenRepository.findById(req.getLieferantId()).orElse(null);
            aenderungen.merke("Lieferant",
                    beleg.getLieferant() != null ? beleg.getLieferant().getId() : null,
                    l != null ? l.getId() : null);
            beleg.setLieferant(l);
            // Lieferant erst jetzt gesetzt? Dann entsteht das Lieferanten-Dokument nach dem Commit in eigener
            // Transaktion – ein Fehler dort macht das Speichern nicht rückgängig, doppelt angelegt wird nichts.
            if (l != null && beleg.getDokumentTyp() != null
                    && BelegZuordnungService.istScannerTyp(beleg.getDokumentTyp())) {
                zuordnungService.uebernehmeScannerBelegNachCommit(beleg.getId());
            }
        }
        if (req.getSachkontoId() != null) {
            Sachkonto sk = sachkontoRepository.findById(req.getSachkontoId()).orElse(null);
            aenderungen.merke("Sachkonto",
                    beleg.getSachkonto() != null ? beleg.getSachkonto().getNummer() : null,
                    sk != null ? sk.getNummer() : null);
            beleg.setSachkonto(sk);
        }
        // Kostenstelle 0 oder negativ = abwählen, unbekannte ID setzt zurück.
        if (req.getKostenstelleId() != null) {
            String vorher = beleg.getKostenstelle() != null ? beleg.getKostenstelle().getBezeichnung() : null;
            if (req.getKostenstelleId() <= 0L) {
                beleg.setKostenstelle(null);
                aenderungen.merke("Kostenstelle", vorher, null);
            } else {
                Kostenstelle ks = kostenstelleRepository.findById(req.getKostenstelleId()).orElse(null);
                aenderungen.merke("Kostenstelle", vorher, ks != null ? ks.getBezeichnung() : null);
                beleg.setKostenstelle(ks);
            }
        }
    }

    /**
     * Die Kasse darf nach der Änderung nicht unter den Mindestbestand fallen. Gilt nur, wenn der Beleg danach
     * geprüft ist und eine Bar-Kategorie hat; Belege im Status NEU zählen erst beim Prüfen ins Kassenbuch. Der alte
     * Beitrag wird nur abgezogen, wenn der Beleg vorher schon geprüft war.
     */
    private void pruefeMindestbestand(BelegStatus alterStatus, BelegKategorie alteKategorie, BigDecimal alterBrutto,
                                      Beleg beleg) {
        if (beleg.getStatus() != BelegStatus.VALIDIERT) {
            return;
        }
        BelegKategorie neueKategorie = beleg.getBelegKategorie();
        if (neueKategorie == null || !neueKategorie.istKassenBewegung()) {
            // Wechsel weg von der Kasse kann den Saldo nur erhöhen.
            return;
        }
        boolean warGeprueft = alterStatus == BelegStatus.VALIDIERT;
        BigDecimal projiziert = kasseSaldoService.projiziereSaldo(
                warGeprueft ? alteKategorie : null, warGeprueft ? alterBrutto : null,
                neueKategorie, beleg.getBetragBrutto());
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
