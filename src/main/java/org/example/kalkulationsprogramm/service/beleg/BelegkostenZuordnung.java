package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.Bestellung.BelegZuordnungDto;
import org.example.kalkulationsprogramm.dto.Bestellung.GeschaeftsdatenDto;
import org.example.kalkulationsprogramm.dto.Bestellung.ProjektAnteil;
import org.example.kalkulationsprogramm.dto.Bestellung.ZuordnungDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService;
import org.example.kalkulationsprogramm.util.MwstSatz;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * „Belegkosten zuordnen“: Belege ohne Lieferanten-Dokument (Parkschein, Porto) bekommen ihre Kostenstelle direkt am
 * Beleg. Belege mit Lieferant stehen in der Bestellkette ({@link BelegKette}) und werden dort zugeordnet.
 */
@Service
@RequiredArgsConstructor
public class BelegkostenZuordnung {

    private static final BigDecimal HUNDERT = BigDecimal.valueOf(100);

    private final BelegRepository belege;
    private final BelegKostenstellenAnteilRepository anteilRepository;
    private final KostenstelleRepository kostenstellen;
    private final LieferantDokumentRepository dokumente;
    private final DoppelSuche doppel;
    private final BelegAuditService auditService;
    private final KostenstellenVorschlag vorschlag;

    /** Eine Seite offener Belege, neueste zuerst; die Vorschläge kommen gebündelt für die ganze Seite. */
    @Transactional(readOnly = true)
    public Seite<BelegZuordnungDto> offene(int seite, int groesse, String suche) {
        Page<Beleg> treffer = belege.findeOhneKostenzuordnung(BelegListe.suchmuster(suche),
                SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, Sort.unsorted()));
        Map<Long, BelegDto.VorschlagDto> vorschlaege = vorschlag.fuer(treffer.getContent());
        return Seite.aus(treffer, b -> zeile(b, vorschlaege.get(b.getId())));
    }

    @Transactional(readOnly = true)
    public Optional<GeschaeftsdatenDto> daten(Long belegId) {
        return belege.findById(belegId).map(beleg -> {
            GeschaeftsdatenDto dto = new GeschaeftsdatenDto();
            dto.id = beleg.getId();
            dto.dokumentNummer = beleg.getBelegNummer();
            dto.dokumentDatum = beleg.getBelegDatum();
            dto.betragNetto = beleg.getBuchungsbetragNetto();
            dto.betragBrutto = beleg.getBuchungsbetragBrutto();
            dto.mwstSatz = MwstSatz.alsAnteil(beleg.getMwstSatz());
            if (beleg.getLieferant() != null) {
                dto.lieferantId = beleg.getLieferant().getId();
                dto.lieferantName = beleg.getLieferant().getLieferantenname();
            }
            dto.vorschlagKostenstelle = vorschlag.fuer(beleg);
            return dto;
        });
    }

    @Transactional(readOnly = true)
    public List<ZuordnungDto> zuordnungen(Long belegId) {
        Beleg beleg = belege.findById(belegId).orElse(null);
        if (beleg == null) {
            return List.of();
        }
        List<BelegKostenstellenAnteil> anteile = anteilRepository.findByBelegId(belegId);
        if (!anteile.isEmpty()) {
            return anteile.stream().map(BelegkostenZuordnung::ausAnteil).toList();
        }
        return beleg.getKostenstelle() == null ? List.of() : List.of(ausDirekterKostenstelle(beleg));
    }

    private void pruefeKostenZaehlenHier(Beleg beleg) {
        if (beleg.istStorniert() || beleg.getStornoFuerBelegId() != null) {
            throw konflikt("Dieser Beleg wurde storniert und trägt keine Kosten mehr.");
        }
        if (beleg.getStatus() == BelegStatus.VERWORFEN) {
            throw konflikt("Dieser Beleg wurde verworfen und trägt keine Kosten mehr.");
        }
        Optional<LieferantDokument> dokument = dokumente.findByBelegId(beleg.getId());
        if (dokument.isEmpty() && doppel.istDoppel(beleg)) {
            throw konflikt("Diese Rechnung gibt es bei diesem Lieferanten schon. Ordne sie unter Bestellungen zu.");
        }
        // Ein Lieferschein aus dem Scanner trägt selbst keine Kosten, sie zählen weiter am Beleg.
        if (dokument.filter(d -> d.getTyp() != LieferantDokumentTyp.LIEFERSCHEIN).isPresent()) {
            throw konflikt("Dieser Beleg steht inzwischen unter Bestellungen. Ordne ihn dort zu.");
        }
    }

    private static ResponseStatusException konflikt(String meldung) {
        return new ResponseStatusException(HttpStatus.CONFLICT, meldung);
    }

    /**
     * Ersetzt alle Kostenstellen des Belegs.
     *
     * @return Anzahl gespeicherter Zuordnungen
     * @throws IllegalArgumentException mit einer Meldung für den Nutzer
     * @throws ResponseStatusException  409, wenn die Kosten des Belegs hier nicht (mehr) zählen; das Fenster war dann
     *                                  schon offen, als sich der Beleg geändert hat
     */
    @Transactional
    public int ordneZu(Long belegId, List<ProjektAnteil> gewuenscht, FrontendUserProfile zugeordnetVon) {
        Beleg beleg = belege.findByIdZumAendern(belegId)
                .orElseThrow(() -> new IllegalArgumentException("Beleg nicht gefunden"));
        if (!beleg.istKostenrelevant()) {
            throw new IllegalArgumentException("Dieser Kassenvorgang kann keiner Kostenstelle zugeordnet werden");
        }
        pruefeKostenZaehlenHier(beleg);
        BigDecimal netto = beleg.getBuchungsbetragNetto();
        List<Anteil> anteile = geprueft(gewuenscht, netto);
        anteilRepository.deleteByBelegId(beleg.getId());

        Anteil erster = anteile.get(0);
        if (anteile.size() == 1 && erster.istAlles(netto)) {
            beleg.setKostenstelle(erster.kostenstelle());
            belege.save(beleg);
            // Auch die Kostenstelle ist Kontierung und damit protokollpflichtig. Sie bleibt nach der
            // Festschreibung änderbar, aber nur, weil jede Änderung daran sichtbar bleibt.
            auditService.protokolliereAenderung(beleg, null,
                    "Kostenstelle zugeordnet: " + erster.kostenstelle().getBezeichnung(), null);
            return 1;
        }
        beleg.setKostenstelle(null);
        belege.save(beleg);
        int startJahr = (beleg.getBelegDatum() != null ? beleg.getBelegDatum() : LocalDate.now()).getYear();
        anteilRepository.saveAll(anteile.stream()
                .map(a -> a.amBeleg(beleg, startJahr, zugeordnetVon)).toList());
        auditService.protokolliereAenderung(beleg, null,
                "Kostenstellen-Aufteilung neu gesetzt (" + anteile.size() + " Anteile)", null);
        return anteile.size();
    }

    private List<Anteil> geprueft(List<ProjektAnteil> gewuenscht, BigDecimal netto) {
        if (gewuenscht == null || gewuenscht.isEmpty()) {
            throw new IllegalArgumentException("Keine Kostenstellen-Zuordnung angegeben");
        }
        List<Anteil> anteile = new ArrayList<>();
        BigDecimal prozentSumme = BigDecimal.ZERO;
        BigDecimal betragSumme = BigDecimal.ZERO;
        for (ProjektAnteil wunsch : gewuenscht) {
            Anteil anteil = geprueft(wunsch);
            anteile.add(anteil);
            if (anteil.prozent() != null) {
                prozentSumme = prozentSumme.add(anteil.prozent());
            } else {
                betragSumme = betragSumme.add(anteil.betrag());
            }
        }
        if (prozentSumme.compareTo(HUNDERT) > 0) {
            throw new IllegalArgumentException("Summe der Prozent-Anteile darf 100% nicht überschreiten");
        }
        if (netto != null && betragSumme.compareTo(netto) > 0) {
            throw new IllegalArgumentException("Summe der Beträge darf den Belegbetrag nicht überschreiten");
        }
        return anteile;
    }

    private Anteil geprueft(ProjektAnteil wunsch) {
        if (wunsch == null || wunsch.projektId == null && wunsch.kostenstelleId == null) {
            throw new IllegalArgumentException("Kostenstelle fehlt");
        }
        if (wunsch.projektId != null) {
            throw new IllegalArgumentException(
                    "Belege ohne E-Mail-Import können nur Kostenstellen zugeordnet werden");
        }
        Kostenstelle kostenstelle = kostenstellen.findById(wunsch.kostenstelleId).orElseThrow(
                () -> new IllegalArgumentException("Kostenstelle nicht gefunden: " + wunsch.kostenstelleId));
        if (wunsch.prozentanteil != null && wunsch.betrag != null) {
            throw new IllegalArgumentException("Nur Prozent oder Betrag angeben");
        }
        if (wunsch.prozentanteil == null && wunsch.betrag == null) {
            throw new IllegalArgumentException("Prozent oder Betrag fehlt");
        }
        if (wunsch.prozentanteil != null
                && (wunsch.prozentanteil.signum() < 0 || wunsch.prozentanteil.compareTo(HUNDERT) > 0)) {
            throw new IllegalArgumentException("Prozent muss zwischen 0 und 100 liegen");
        }
        if (wunsch.betrag != null && wunsch.betrag.signum() <= 0) {
            throw new IllegalArgumentException("Betrag muss größer als 0 sein");
        }
        Integer jahre = LieferantDokumentZuordnungService.normalisiereStreckungJahre(wunsch.streckungJahre);
        if (jahre == null) {
            throw new IllegalArgumentException("Streckung darf höchstens 20 Jahre betragen");
        }
        return new Anteil(kostenstelle, wunsch.prozentanteil, wunsch.betrag, wunsch.beschreibung, jahre);
    }

    private static BelegZuordnungDto zeile(Beleg beleg, BelegDto.VorschlagDto vorschlag) {
        BelegZuordnungDto dto = new BelegZuordnungDto();
        dto.id = beleg.getId();
        dto.belegNummer = beleg.getBelegNummer();
        dto.belegDatum = beleg.getBelegDatum();
        dto.beschreibung = beleg.getBeschreibung();
        dto.betragNetto = beleg.getBuchungsbetragNetto();
        dto.betragBrutto = beleg.getBuchungsbetragBrutto();
        dto.lieferantName = beleg.getLieferant() != null ? beleg.getLieferant().getLieferantenname() : null;
        dto.originalDateiname = beleg.getOriginalDateiname();
        dto.mimeType = beleg.getMimeType();
        dto.pdfUrl = "/api/buchhaltung/belege/" + beleg.getId() + "/datei";
        dto.vorschlagKostenstelle = vorschlag;
        return dto;
    }

    private static ZuordnungDto ausAnteil(BelegKostenstellenAnteil a) {
        ZuordnungDto dto = ausBeleg(a.getBeleg(), a.getKostenstelle());
        dto.id = a.getId();
        dto.quelle = "BELEG_SPLIT";
        dto.betrag = a.getBerechneterBetrag();
        dto.prozentanteil = a.getProzent() != null ? BigDecimal.valueOf(a.getProzent()) : null;
        dto.beschreibung = a.getBeschreibung();
        dto.streckungJahre = a.getStreckungJahre();
        dto.streckungStartJahr = a.getStreckungStartJahr();
        dto.jahresanteil = a.getJahresanteil();
        dto.zugeordnetAm = a.getZugeordnetAm();
        dto.zugeordnetVonName = a.getZugeordnetVon() != null ? a.getZugeordnetVon().getDisplayName() : null;
        return dto;
    }

    private static ZuordnungDto ausDirekterKostenstelle(Beleg beleg) {
        ZuordnungDto dto = ausBeleg(beleg, beleg.getKostenstelle());
        dto.id = beleg.getId();
        dto.quelle = "BELEG_DIREKT";
        dto.betrag = beleg.getBuchungsbetragNetto();
        dto.prozentanteil = HUNDERT;
        dto.streckungJahre = 1;
        dto.streckungStartJahr = beleg.getBelegDatum() != null ? beleg.getBelegDatum().getYear() : null;
        dto.jahresanteil = dto.betrag;
        dto.beschreibung = beleg.getBeschreibung();
        dto.zugeordnetAm = beleg.getValidiertAm() != null ? beleg.getValidiertAm() : beleg.getUploadDatum();
        return dto;
    }

    private static ZuordnungDto ausBeleg(Beleg beleg, Kostenstelle kostenstelle) {
        ZuordnungDto dto = new ZuordnungDto();
        dto.belegId = beleg.getId();
        dto.kostenstelleId = kostenstelle.getId();
        dto.kostenstelleName = kostenstelle.getBezeichnung();
        dto.lieferantName = beleg.getLieferant() != null ? beleg.getLieferant().getLieferantenname() : null;
        dto.bestellnummer = beleg.getBelegNummer();
        dto.dokumentDatum = beleg.getBelegDatum();
        return dto;
    }

    /** Geprüfter Anteil: entweder Prozent oder Betrag. */
    private record Anteil(Kostenstelle kostenstelle, BigDecimal prozent, BigDecimal betrag, String beschreibung,
                          int streckungJahre) {

        /**
         * Trägt eine Kostenstelle den ganzen Beleg, steht sie direkt am Beleg. Eine Streckung über Jahre braucht
         * einen eigenen Anteil.
         */
        boolean istAlles(BigDecimal netto) {
            return streckungJahre <= 1 && (prozent != null ? prozent.compareTo(HUNDERT) == 0
                    : netto != null && betrag.compareTo(netto) == 0);
        }

        BelegKostenstellenAnteil amBeleg(Beleg beleg, int startJahr, FrontendUserProfile zugeordnetVon) {
            BelegKostenstellenAnteil anteil = new BelegKostenstellenAnteil();
            anteil.setBeleg(beleg);
            anteil.setKostenstelle(kostenstelle);
            anteil.setBeschreibung(beschreibung);
            anteil.setZugeordnetVon(zugeordnetVon);
            anteil.setStreckungStartJahr(startJahr);
            anteil.setStreckungJahre(streckungJahre);
            if (prozent != null) {
                anteil.setProzent(prozent.intValue());
            } else {
                anteil.setAbsoluterBetrag(betrag);
            }
            anteil.berechneAnteil(beleg.getBuchungsbetragNetto(), beleg.getBuchungsbetragBrutto());
            return anteil;
        }
    }
}
