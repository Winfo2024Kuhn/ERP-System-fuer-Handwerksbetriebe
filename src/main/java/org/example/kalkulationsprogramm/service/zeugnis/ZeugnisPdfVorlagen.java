package org.example.kalkulationsprogramm.service.zeugnis;

import java.nio.file.Path;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ZeugnisAufteilung;
import org.example.kalkulationsprogramm.domain.ZeugnisTeil;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisAufteilungRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisTeilRepository;
import org.example.kalkulationsprogramm.service.zeugnis.ProjektZeugnisRechner.Eintrag;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Lädt alles, was {@link ZeugnisPdf} zum Schneiden braucht, in einer kurzen Lesetransaktion. Zurück kommen nur fertige
 * Werte, keine Entities: Das Schneiden dauert, dabei soll keine Datenbankverbindung belegt sein.
 */
@Component
@RequiredArgsConstructor
class ZeugnisPdfVorlagen {

    private static final String OHNE_NAMEN = "Werkstoffzeugnis";

    private final ZeugnisTeilRepository teile;
    private final ZeugnisAufteilungRepository aufteilungen;
    private final ProjektRepository projekte;
    private final ProjektZeugnisOrdner ordner;
    private final ProjektZeugnisRechner rechner;
    private final ZeugnisDateien dateien;

    /**
     * Ein Teil und die Datei, in der er steckt.
     *
     * @param datei  {@code null}, wenn sie fehlt
     * @param pdf    {@code null}, wenn es keine PDF ist, z. B. ein Foto
     * @param seiten {@code null} = alle
     */
    record Stueck(Long dokumentId, Path datei, Path pdf, String dateiname, String seiten, String bezeichnung,
            String lieferant) {
    }

    /** @param name Grundlage für den Dateinamen */
    record Vorlage(List<Stueck> stuecke, String name) {
    }

    @Transactional(readOnly = true)
    public Vorlage teil(Long teilId) {
        ZeugnisTeil teil = teile.findeTeil(teilId).orElseThrow(ZeugnisAnsicht::nichtGefunden);
        return new Vorlage(List.of(stueck(teil)), teil.getBezeichnung());
    }

    @Transactional(readOnly = true)
    public Vorlage dokument(Long dokumentId) {
        LieferantDokument dokument = finde(dokumentId);
        return new Vorlage(List.of(stueck(dokument, null, OHNE_NAMEN)), OHNE_NAMEN);
    }

    /** Nur die Teile, die zu diesem Projekt gehören. */
    @Transactional(readOnly = true)
    public Vorlage dokumentImProjekt(Long dokumentId, Long projektId) {
        finde(dokumentId);
        List<Stueck> eigene = rechner.rechne(projektId).eintraege().stream().map(Eintrag::teil)
                .filter(t -> t.getAufteilung().getDokumentId().equals(dokumentId)).map(this::stueck).toList();
        if (eigene.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Dieses Zeugnis gehört nicht zum Projekt.");
        }
        return new Vorlage(eigene, OHNE_NAMEN);
    }

    /** Alle Teile des Projekts in der Reihenfolge der Liste. */
    @Transactional(readOnly = true)
    public Vorlage projekt(Long projektId) {
        ordner.pruefeProjekt(projektId);
        List<Stueck> alle = rechner.rechne(projektId).eintraege().stream().map(Eintrag::teil).map(this::stueck).toList();
        if (alle.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Zu diesem Projekt gibt es noch keine Zeugnisse.");
        }
        return new Vorlage(alle, projekte.findById(projektId).map(Projekt::getAuftragsnummer).orElse("Projekt"));
    }

    private LieferantDokument finde(Long dokumentId) {
        return aufteilungen.findeZeugnis(dokumentId).map(ZeugnisAufteilung::getDokument)
                .orElseThrow(ZeugnisAnsicht::nichtGefunden);
    }

    private Stueck stueck(ZeugnisTeil teil) {
        return stueck(teil.getAufteilung().getDokument(), teil.getSeiten(), teil.getBezeichnung());
    }

    private Stueck stueck(LieferantDokument dokument, String seiten, String bezeichnung) {
        return new Stueck(dokument.getId(), dateien.datei(dokument).orElse(null), dateien.pdf(dokument).orElse(null),
                dokument.getEffektiverDateiname(), seiten, bezeichnung, dokument.getLieferant().getLieferantenname());
    }
}
