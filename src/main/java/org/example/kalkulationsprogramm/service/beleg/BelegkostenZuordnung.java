package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.Bestellung.BelegZuordnungDto;
import org.example.kalkulationsprogramm.dto.Bestellung.GeschaeftsdatenDto;
import org.example.kalkulationsprogramm.dto.Bestellung.ProjektAnteil;
import org.example.kalkulationsprogramm.dto.Bestellung.ZuordnungDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.util.ProjektKennzeichen;
import org.example.kalkulationsprogramm.util.MwstSatz;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * „Kosten zuordnen“ unter Bestellungen: Belege ohne Lieferanten-Dokument (Kassenbon, Parkschein) bekommen Projekte und
 * Kostenstellen direkt am Beleg. Eine Rechnung kommt erst nach dem Prüfen dran ({@link BelegPlatz#istUngepruefteRechnung}):
 * Dann steht sie in der Bestellkette ({@link BelegKette}) und wird dort zugeordnet. Was schon am Beleg stand, zieht mit
 * um ({@link BelegKostenUmzug}).
 */
@Service
@RequiredArgsConstructor
public class BelegkostenZuordnung {

    private static final BigDecimal HUNDERT = BigDecimal.valueOf(100);

    private final BelegRepository belege;
    private final BelegKostenstellenAnteilRepository anteilRepository;
    private final BelegAnteilWunsch wuensche;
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
            dto.bar = BelegPlatz.istBar(beleg);
            dto.kassenbon = BelegPlatz.istKassenbon(beleg);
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
        if (dokument.isEmpty() && doppel.finde(beleg).filter(BelegDokumente::traegtKosten).isPresent()) {
            throw konflikt("Diese Rechnung gibt es bei diesem Lieferanten schon. Ordne sie unter Bestellungen zu.");
        }
        if (dokument.filter(BelegDokumente::traegtKosten).isPresent()) {
            throw konflikt("Dieser Beleg steht inzwischen unter Bestellungen. Ordne ihn dort zu.");
        }
    }

    private static ResponseStatusException konflikt(String meldung) {
        return new ResponseStatusException(HttpStatus.CONFLICT, meldung);
    }

    /**
     * Ersetzt alle Projekte und Kostenstellen des Belegs.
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
            throw new IllegalArgumentException("Dieser Kassenvorgang trägt keine Kosten.");
        }
        pruefeKostenZaehlenHier(beleg);
        if (BelegPlatz.istUngepruefteRechnung(beleg)) {
            throw new IllegalArgumentException(BelegPlatz.istBar(beleg) ? "Prüf die Rechnung zuerst in der Kasse."
                    : "Prüf die Rechnung zuerst unter Belege.");
        }
        BigDecimal netto = beleg.getBuchungsbetragNetto();
        List<BelegAnteilWunsch.Anteil> anteile = wuensche.geprueft(gewuenscht, beleg);
        anteilRepository.deleteByBelegId(beleg.getId());

        BelegAnteilWunsch.Anteil erster = anteile.get(0);
        if (anteile.size() == 1 && erster.istAllesAufEinerKostenstelle(netto)) {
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
        anteilRepository.saveAll(anteile.stream()
                .map(a -> a.amBeleg(beleg, zugeordnetVon)).toList());
        auditService.protokolliereAenderung(beleg, null,
                anteile.size() == 1 && erster.projekt() != null
                        ? "Projekt zugeordnet: " + erster.projekt().getBauvorhaben()
                        : "Aufteilung der Kosten neu gesetzt (" + anteile.size() + " Anteile)", null);
        return anteile.size();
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
        dto.bar = BelegPlatz.istBar(beleg);
        dto.kassenbon = BelegPlatz.istKassenbon(beleg);
        return dto;
    }

    private static ZuordnungDto ausAnteil(BelegKostenstellenAnteil a) {
        ZuordnungDto dto = ausBeleg(a.getBeleg());
        Projekt projekt = a.getProjekt();
        if (projekt != null) {
            dto.projektId = projekt.getId();
            dto.projektName = projekt.getBauvorhaben();
            dto.projektAuftragsnummer = ProjektKennzeichen.auftragsnummer(projekt);
            dto.projektKunde = ProjektKennzeichen.kunde(projekt);
        } else {
            setzeKostenstelle(dto, a.getKostenstelle());
        }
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
        ZuordnungDto dto = ausBeleg(beleg);
        setzeKostenstelle(dto, beleg.getKostenstelle());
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

    private static void setzeKostenstelle(ZuordnungDto dto, Kostenstelle kostenstelle) {
        dto.kostenstelleId = kostenstelle.getId();
        dto.kostenstelleName = kostenstelle.getBezeichnung();
    }

    private static ZuordnungDto ausBeleg(Beleg beleg) {
        ZuordnungDto dto = new ZuordnungDto();
        dto.belegId = beleg.getId();
        dto.lieferantName = beleg.getLieferant() != null ? beleg.getLieferant().getLieferantenname() : null;
        dto.bestellnummer = beleg.getBelegNummer();
        dto.dokumentDatum = beleg.getBelegDatum();
        return dto;
    }
}
