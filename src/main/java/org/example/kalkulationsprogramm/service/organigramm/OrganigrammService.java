package org.example.kalkulationsprogramm.service.organigramm;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammAnzeige;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammBausteineDto;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammDto;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammDto.Aenderungen;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammDto.Firma;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammInhalt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammSpeichernDto;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammAblage.Gespeichert;
import org.example.kalkulationsprogramm.service.organigramm.pdf.OrganigrammPdf;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.service.pdf.PdfFirmenDesign;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Das Organigramm des Betriebs laden, speichern und drucken ({@code docs/organigramm-api.md}). Festgehaltene Stände:
 * {@link OrganigrammStandService}. Rechte prüfen die Controller.
 */
@Service
@RequiredArgsConstructor
public class OrganigrammService {

    /** Änderungen in den Stammdaten seit dem Speichern dieser Version. */
    public record SeitDemSpeichern(long version, OrganigrammAenderungen aenderungen) {
    }

    private final OrganigrammAblage ablage;
    private final OrganigrammStammdatenLader stammdaten;
    private final PdfFirmenDesign firmenDesign;
    private final Clock clock;

    /** @param mitAenderungen nur für Admins; alle anderen bekommen leere {@code aenderungen} */
    @Transactional(readOnly = true)
    public OrganigrammDto lade(boolean mitAenderungen) {
        return ablage.lade().map(g -> antwort(g, stammdaten.laden(), mitAenderungen))
                .orElseGet(() -> new OrganigrammDto(false, 0, null, null, null, firma(), Aenderungen.KEINE));
    }

    /** Prüft und speichert. Danach meldet die Glocke nur noch, was der Nutzer dabei noch nicht gesehen hatte. */
    @Transactional
    public OrganigrammDto speichere(OrganigrammSpeichernDto eingabe, String von) {
        OrganigrammInhalt neu = OrganigrammPruefung.pruefe(eingabe.inhalt());
        OrganigrammPruefung.pruefeBekannt(eingabe.bekannt());
        Optional<Gespeichert> vorher = ablage.sperre(eingabe.version());
        OrganigrammStammdaten heute = stammdaten.laden();
        heute.pruefeVerweise(neu, vorher.map(Gespeichert::inhalt).orElse(null));
        OrganigrammMerker bisher = vorher.map(Gespeichert::merker).orElse(OrganigrammMerker.LEER);
        return uebernehme(vorher, neu, OrganigrammMerker.aus(neu, heute, bisher, bisher, eingabe.bekannt()), heute, von);
    }

    /**
     * Speichert ein schon geprüftes Blatt über dem gesperrten bisherigen.
     *
     * @param vorher das gesperrte bisherige, leer beim ersten Speichern
     */
    OrganigrammDto uebernehme(Optional<Gespeichert> vorher, OrganigrammInhalt blatt, OrganigrammMerker merker,
            OrganigrammStammdaten heute, String von) {
        return antwort(ablage.schreibe(vorher, blatt, merker, von), heute, true);
    }

    /** Leer, solange nichts gespeichert ist. */
    @Transactional(readOnly = true)
    public Optional<SeitDemSpeichern> seitDemSpeichern() {
        return ablage.lade().map(g -> {
            OrganigrammStammdaten heute = stammdaten.laden();
            return new SeitDemSpeichern(g.version(), OrganigrammAenderungen.seit(g.merker(), aufgeloest(g, heute), heute));
        });
    }

    /** Das gespeicherte Organigramm mit den heutigen Namen. */
    @Transactional(readOnly = true)
    public byte[] pdf() {
        Gespeichert g = ablage.lade().orElseThrow(OrganigrammAblage::nochKeins);
        return drucke(aufgeloest(g, stammdaten.laden()));
    }

    /** Was gerade im Editor steht; speichert nichts. */
    @Transactional(readOnly = true)
    public byte[] pdfEntwurf(OrganigrammInhalt inhalt) {
        OrganigrammInhalt blatt = OrganigrammPruefung.pruefe(inhalt);
        Optional<Gespeichert> gespeichert = ablage.lade();
        OrganigrammStammdaten heute = stammdaten.laden();
        heute.pruefeVerweise(blatt, gespeichert.map(Gespeichert::inhalt).orElse(null));
        return drucke(OrganigrammAufloesung.loese(blatt, heute,
                gespeichert.map(Gespeichert::merker).orElse(OrganigrammMerker.LEER)));
    }

    @Transactional(readOnly = true)
    public OrganigrammBausteineDto bausteine() {
        OrganigrammStammdaten heute = stammdaten.laden();
        return new OrganigrammBausteineDto(heute.aktive().stream().map(p -> new OrganigrammBausteineDto.Person(p.id(),
                p.name(), p.positionId(), p.positionName(), p.abteilungen(), p.geschaeftsfuehrung())).toList(),
                heute.abteilungenAlsListe(), heute.positionenAlsListe());
    }

    static OrganigrammAnzeige aufgeloest(Gespeichert g, OrganigrammStammdaten heute) {
        return OrganigrammAufloesung.loese(g.inhalt(), heute, g.merker());
    }

    private OrganigrammDto antwort(Gespeichert g, OrganigrammStammdaten heute, boolean mitAenderungen) {
        OrganigrammAnzeige blatt = aufgeloest(g, heute);
        return new OrganigrammDto(true, g.version(), g.geaendertAm(), g.geaendertVon(), blatt, firma(),
                mitAenderungen ? aenderungen(OrganigrammAenderungen.seit(g.merker(), blatt, heute)) : Aenderungen.KEINE);
    }

    private static Aenderungen aenderungen(OrganigrammAenderungen a) {
        return new Aenderungen(a.neueMitarbeiter(), a.anzahlAusgeschieden(), a.neueAbteilungen(),
                a.entfalleneAbteilungen().size());
    }

    private Firma firma() {
        PdfDesign design = firmenDesign.laden();
        return new Firma(design.firmenname(), "#%06x".formatted(design.akzent().getRGB() & 0xFFFFFF), design.logo() != null);
    }

    private byte[] drucke(OrganigrammAnzeige blatt) {
        return OrganigrammPdf.erzeuge(blatt, firmenDesign.laden(), LocalDate.now(clock));
    }
}
