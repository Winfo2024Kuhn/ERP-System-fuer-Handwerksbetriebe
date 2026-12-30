package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.WareneingangFoto;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.domain.WareneingangPosition;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantBildDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Eintrag;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Foto;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Klaerung;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Kontrolle;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Nachweis;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Position;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Reklamation;
import org.example.kalkulationsprogramm.dto.WareneingangDto;
import org.example.kalkulationsprogramm.mapper.LieferantBildMapper;
import org.example.kalkulationsprogramm.repository.LieferungStandRepository;
import org.example.kalkulationsprogramm.repository.WareneingangFotoRepository;
import org.example.kalkulationsprogramm.repository.WareneingangKontrolleRepository;
import org.example.kalkulationsprogramm.service.wareneingang.LieferungsPositionen.Vergleich;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Der Nachweis einer Lieferung für Büro und Prüfer: was bestellt, geliefert und kontrolliert wurde, mit Fotos, Belegen
 * und Verlauf. Ist kontrolliert, gilt die Kopie von damals, sonst der Vergleich von jetzt.
 */
@Service
@RequiredArgsConstructor
public class NachweisAbfrage {

    private final LieferungStandRepository lieferungen;
    private final WareneingangEinstellung einstellung;
    private final LieferungZeilen zeilen;
    private final LieferungsPositionen vergleich;
    private final WareneingangKontrolleRepository kontrollen;
    private final WareneingangFotoRepository fotos;
    private final NachweisBelege belege;
    private final WareneingangVerlaufBuch verlauf;
    private final TransactionTemplate transaktion;

    /**
     * @param projektId      {@code null} = die ganze Lieferung
     * @param sichtbar       Dokumentarten, die der Angemeldete sehen darf
     * @param darfBearbeiten geht unverändert in die Antwort
     * @throws org.springframework.web.server.ResponseStatusException 404, wenn es die Lieferung nicht gibt
     */
    public Nachweis lade(Long id, Long projektId, Set<LieferantDokumentTyp> sichtbar, boolean darfBearbeiten) {
        transaktion.executeWithoutResult(s -> zeile(id));
        vergleich.stelleBereit(id);
        return transaktion.execute(s -> baue(id, projektId, sichtbar, darfBearbeiten));
    }

    /**
     * Der ganze Verlauf in Seiten; die erste steht auch im Nachweis. Leer, solange niemand kontrolliert hat.
     *
     * @throws org.springframework.web.server.ResponseStatusException 404, wenn es die Lieferung nicht gibt
     */
    public Seite<Eintrag> verlauf(Long id, Pageable seite) {
        return transaktion.execute(s -> {
            zeile(id);
            return verlaufVon(kontrollen.findeZuLieferschein(id).orElse(null), seite);
        });
    }

    private Seite<Eintrag> verlaufVon(WareneingangKontrolle kontrolle, Pageable seite) {
        return kontrolle == null ? new Seite<>(List.of(), 0, seite.getPageNumber(), seite.getPageSize())
                : verlauf.seite(kontrolle, seite);
    }

    private Nachweis baue(Long id, Long projektId, Set<LieferantDokumentTyp> sichtbar, boolean darfBearbeiten) {
        LieferungStandRepository.Zeile zeile = zeile(id);
        Vergleich live = vergleich.vergleiche(id);
        WareneingangKontrolle kontrolle = kontrollen.findeZuLieferschein(id).orElse(null);
        List<Position> positionen = kontrolle == null
                ? live.positionen().stream().map(NachweisAbfrage::ausVergleich).toList()
                : ausKontrolle(kontrolle);
        Optional<List<Integer>> ausschnitt = projektId == null ? Optional.empty()
                : belege.stellenDesProjekts(id, projektId, positionen.stream().map(NachweisAbfrage::alsWare).toList());
        Seite<Eintrag> ersteSeite = verlaufVon(kontrolle, PageRequest.ofSize(SeitenAnfrage.MAX_GROESSE));
        return new Nachweis(zeilen.aus(List.of(zeile), einstellung.istErweitert()).getFirst(),
                sichtbar.contains(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG) ? live.bestellung() : null,
                kontrolle == null ? null : kontrolle(kontrolle),
                ausschnitt.map(stellen -> stellen.stream().map(positionen::get).toList()).orElse(positionen),
                kontrolle == null ? List.of()
                        : fotos.findeZuKontrolle(kontrolle.getId()).stream().map(NachweisAbfrage::foto).toList(),
                belege.zu(id, sichtbar), ersteSeite.eintraege(), ersteSeite.gesamt(), darfBearbeiten,
                ausschnitt.isPresent());
    }

    private LieferungStandRepository.Zeile zeile(Long id) {
        return lieferungen.finde(id).orElseThrow(WareneingangZugriff::nichtGefunden);
    }

    private static Kontrolle kontrolle(WareneingangKontrolle k) {
        LieferantReklamation r = k.getReklamation();
        return new Kontrolle(k.getId(), k.getVersion(), k.getKontrolliertAm(),
                WareneingangVerlaufBuch.name(k.getMitarbeiter()), k.getErgebnis(),
                r == null ? null : new Reklamation(r.getId(), r.getStatus(), r.getBeschreibung()),
                k.getKlaerungErgebnis() == null || k.hatOffeneReklamation() ? null
                        : new Klaerung(k.getKlaerungErgebnis(), k.getKlaerungAm(),
                                WareneingangVerlaufBuch.name(k.getKlaerungVon()), k.getKlaerungBemerkung()));
    }

    private static List<Position> ausKontrolle(WareneingangKontrolle kontrolle) {
        List<WareneingangPosition> offen = kontrolle.offeneMaengel();
        return kontrolle.getPositionen().stream().map(p -> ausKontrolle(p, offen.contains(p))).toList();
    }

    private static Position ausKontrolle(WareneingangPosition p, boolean mangelOffen) {
        return new Position(p.getId(), p.getBezeichnung(), p.getArtikelnummer(), p.getWerkstoff(), p.getAbmessung(),
                p.getCharge(), p.getBestellt(), p.getBestelltEinheit(), p.getLautLieferschein(), p.getSchonGeliefert(),
                p.getAngekommen(), p.getEinheit(), p.getHinweis(), p.getMangel(), mangelOffen,
                p.getBemerkung());
    }

    private static Position ausVergleich(WareneingangDto.Position p) {
        return new Position(null, p.bezeichnung(), p.artikelnummer(), p.werkstoff(), p.abmessung(), p.charge(),
                p.bestellt(), p.bestelltEinheit(), p.lautLieferschein(), p.schonGeliefert(), null, p.einheit(),
                p.hinweis(), null, false, null);
    }

    private static ProjektAusschnitt.Position alsWare(Position p) {
        return new ProjektAusschnitt.Position(new GespeichertePosition(p.id(), null, PositionsArt.WARE,
                p.artikelnummer(), p.bezeichnung(), p.lautLieferschein(), p.einheit(), p.werkstoff(), p.charge(),
                p.abmessung()), p.hinweis() != WareneingangHinweis.FEHLT_AUF_LIEFERSCHEIN);
    }

    private static Foto foto(WareneingangFoto f) {
        LieferantBildDto bild = LieferantBildMapper.zuDto(f.getBild());
        return new Foto(f.getId(), f.getPosition() == null ? null : f.getPosition().getId(), bild.url,
                bild.vorschauUrl);
    }
}
