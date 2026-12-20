package org.example.kalkulationsprogramm.service.preisuebernahme;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;

import org.example.kalkulationsprogramm.dto.Lieferant.ArtikelVorschlagDto;
import org.example.kalkulationsprogramm.dto.Lieferant.OffeneArtikelnummerDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.repository.LieferantArtikelnummerIgnoriertRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.OffeneArtikelnummerZeile;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Liste „Neue Artikelnummern“ eines Lieferanten ({@code GET /api/lieferanten/{id}/offene-artikelnummern}):
 * Nummern aus gespeicherten Rechnungen, Angeboten und Auftragsbestätigungen, die noch keinem Artikel
 * zugeordnet sind – mit Vorschlag, welcher Artikel passen könnte. Was „offen“ heißt, steht in
 * {@link org.example.kalkulationsprogramm.repository.OffeneArtikelnummernRepositoryErweiterung}.
 */
@Service
@RequiredArgsConstructor
public class OffeneArtikelnummern {

    private final LieferantenRepository lieferanten;
    private final LieferantArtikelnummerIgnoriertRepository offene;
    private final ArtikelVorschlaege vorschlaege;

    /**
     * @param sichtbar Belegarten, die der Aufrufer sehen darf; nur Nummern aus deren Preis-Belegarten erscheinen
     *                (keine → leere Seite)
     * @param seite   ab 0, negative Werte werden 0
     * @param groesse 1 … {@value SeitenAnfrage#MAX_GROESSE}
     * @throws ResponseStatusException 404, wenn es den Lieferanten nicht gibt
     */
    @Transactional(readOnly = true)
    public Seite<OffeneArtikelnummerDto> seite(Long lieferantId, Set<LieferantDokumentTyp> sichtbar, int seite,
            int groesse) {
        if (lieferantId == null || !lieferanten.existsById(lieferantId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Lieferant nicht gefunden.");
        }
        Pageable anfrage = SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, null);
        long gesamt = offene.anzahlOffene(lieferantId, sichtbar);
        if (anfrage.getOffset() >= gesamt) {
            return new Seite<>(List.of(), gesamt, anfrage.getPageNumber(), anfrage.getPageSize());
        }
        List<OffeneArtikelnummerZeile> zeilen = offene.offeneSeite(lieferantId, sichtbar, (int) anfrage.getOffset(),
                anfrage.getPageSize());
        Map<String, ArtikelVorschlagDto> vorschlag = vorschlaege.fuer(lieferantId, zeilen);
        List<OffeneArtikelnummerDto> eintraege = zeilen.stream()
                .map(z -> new OffeneArtikelnummerDto(z.externeArtikelnummer(), z.bezeichnung(), z.einzelpreis(),
                        z.preiseinheit(), z.mengeneinheit(), z.belegnummer(), z.belegDatum(), z.dokumentId(),
                        z.anzahlBelege(), vorschlag.get(z.externeArtikelnummer())))
                .toList();
        return new Seite<>(eintraege, gesamt, anfrage.getPageNumber(), anfrage.getPageSize());
    }
}
