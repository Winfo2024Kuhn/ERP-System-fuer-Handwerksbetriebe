package org.example.kalkulationsprogramm.service.preisuebernahme;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Artikel;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantenArtikelPreise;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.Lieferant.ArtikelnummerIgnorierenRequest;
import org.example.kalkulationsprogramm.dto.Lieferant.ArtikelnummerZuordnenRequest;
import org.example.kalkulationsprogramm.dto.Lieferant.ArtikelnummerZuordnungErgebnisDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.ArtikelRepository;
import org.example.kalkulationsprogramm.repository.LieferantArtikelnummerIgnoriertRepository;
import org.example.kalkulationsprogramm.repository.LieferantenArtikelPreiseRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.PreisUebernahmeBelegRepository;
import org.example.kalkulationsprogramm.service.PreisUebernahmeService;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Ordnet eine neue Artikelnummer eines Lieferanten einem Artikel zu oder blendet sie aus
 * ({@code POST /api/lieferanten/{id}/offene-artikelnummern/zuordnen} bzw. {@code …/ignorieren}).
 *
 * <p><b>Zuordnen, Artikel hat schon einen Preis bei diesem Lieferanten:</b> Die neue Nummer wird als neuer
 * aktueller Preisstand gemerkt – mit dem bisherigen Preis, der bisherigen Quelle und dem bisherigen
 * Preisdatum, Notiz „Artikelnummer geändert, vorher …“. Die alte Zeile bleibt in der Historie. Danach
 * laufen alle gespeicherten Rechnungen, Angebote und Auftragsbestätigungen mit dieser Nummer, älteste
 * zuerst, durch die normale Preisübernahme ({@link BelegPreisUebernahme}): Am Ende steht der Preis des
 * neuesten Belegs, ältere Belege überschreiben keinen jüngeren gespeicherten Preis, gleicher Preis legt
 * keinen neuen Stand an. Passt die Einheit des neuesten Belegs nicht zum Artikel, bleibt der Preis stehen.
 *
 * <p><b>Zuordnen, Artikel hat noch keinen Preis bei diesem Lieferanten:</b> Es entsteht eine neue Zeile mit
 * dem Preis, Datum und der Quelle des neuesten Belegs. Bei Einheitenwiderspruch wird nichts gespeichert,
 * die Nummer bleibt offen.
 *
 * <p><b>Ignorieren</b> blendet die Nummer bei diesem Lieferanten dauerhaft aus; idempotent.
 *
 * <p><b>Rechte:</b> {@code sichtbar} sind die Belegarten, die der Aufrufer sehen darf. „Offen“ und die Belege
 * für den Preis zählen nur aus deren Schnittmenge mit {@link PreisQuellen#PREIS_TYPEN}; was er nicht sieht,
 * ist für ihn „nicht offen“ (400). Zugeordnet heißt: Die Nummer ersetzt die bisherige Lieferanten-Nummer des
 * Artikels bei diesem Lieferanten ({@code zugeordnet=true}); in den Fällen ohne gespeicherte Zeile bleibt
 * sie offen ({@code zugeordnet=false}).
 */
@Service
@RequiredArgsConstructor
public class ArtikelnummerZuordnung {

    static final int MAX_LAENGE = 64;
    /** Belege je Abfrageblock beim Nachziehen der Preise. */
    static final int BLOCK = 200;
    private static final int NOTIZ_MAX_LAENGE = 255;
    private static final String NICHT_OFFEN = "Diese Artikelnummer ist nicht offen.";

    private final LieferantenRepository lieferanten;
    private final ArtikelRepository artikelRepository;
    private final LieferantenArtikelPreiseRepository preise;
    private final LieferantArtikelnummerIgnoriertRepository offene;
    private final PreisUebernahmeBelegRepository belege;
    private final BelegPreisUebernahme belegPreisUebernahme;

    @Transactional
    public ArtikelnummerZuordnungErgebnisDto zuordnen(Long lieferantId, Set<LieferantDokumentTyp> sichtbar,
            ArtikelnummerZuordnenRequest eingabe) {
        String nummer = pruefeNummer(eingabe == null ? null : eingabe.externeArtikelnummer());
        Lieferanten lieferant = lieferant(lieferantId);
        Artikel artikel = artikel(eingabe.artikelId());
        String schluessel = BelegPreisUebernahme.schluessel(nummer);
        // Erst sperren, dann entscheiden: ein zweiter gleichzeitiger Klick wartet hier und sieht danach die
        // Nummer schon zugeordnet („nicht offen“) statt einen zweiten aktuellen Stand zu schreiben.
        List<LieferantenArtikelPreise> bisher = preise.sperreAktuelle(artikel.getId(), lieferantId);
        Set<LieferantDokumentTyp> preisTypen = PreisQuellen.sichtbar(sichtbar);
        if (!offene.istOffen(lieferantId, preisTypen, schluessel)) {
            throw new UngueltigeEingabeException(NICHT_OFFEN);
        }

        List<Long> belegIds = belegIds(lieferantId, preisTypen, schluessel);
        Optional<NeuesterPreis> neuester = neuesterPreis(belegIds, schluessel, artikel);
        if (bisher.isEmpty()) {
            return legeAn(lieferant, artikel, nummer, neuester);
        }
        return stelleUm(bisher, nummer, belegIds, schluessel, neuester);
    }

    @Transactional
    public void ignorieren(Long lieferantId, Set<LieferantDokumentTyp> sichtbar,
            ArtikelnummerIgnorierenRequest eingabe) {
        String nummer = pruefeNummer(eingabe == null ? null : eingabe.externeArtikelnummer());
        lieferant(lieferantId);
        String schluessel = BelegPreisUebernahme.schluessel(nummer);
        // Nur ausblenden, was der Aufrufer in der Liste sehen kann; schon ausgeblendet bleibt kein Fehler.
        if (!offene.istOffen(lieferantId, PreisQuellen.sichtbar(sichtbar), schluessel)
                && !offene.existsByLieferantIdAndExterneArtikelnummer(lieferantId, schluessel)) {
            throw new UngueltigeEingabeException(NICHT_OFFEN);
        }
        offene.ignoriere(lieferantId, schluessel, LocalDateTime.now());
    }

    /** Nichts gespeichert – die Nummer bleibt in der Liste offen. */
    private static ArtikelnummerZuordnungErgebnisDto nichtZugeordnet(String hinweis) {
        return new ArtikelnummerZuordnungErgebnisDto(false, false, null, hinweis);
    }

    /** Der neueste Beleg mit dieser Nummer, umgerechnet auf die Einheit des Artikels. */
    private record NeuesterPreis(BelegPreisUebernahme.Beleg beleg, PreisUebernahmeService.Umrechnung umrechnung) {
    }

    /** Fall „noch kein Preis bei diesem Lieferanten“: neue Zeile aus dem neuesten Beleg. */
    private ArtikelnummerZuordnungErgebnisDto legeAn(Lieferanten lieferant, Artikel artikel, String nummer,
            Optional<NeuesterPreis> neuester) {
        if (neuester.isEmpty()) {
            return nichtZugeordnet(ZuordnungsHinweise.KEIN_BELEG);
        }
        NeuesterPreis n = neuester.get();
        if (n.umrechnung().einheitenWiderspruch()) {
            return nichtZugeordnet(widerspruch(n, artikel) + " " + ZuordnungsHinweise.NICHT_ZUGEORDNET);
        }
        BigDecimal preis = n.umrechnung().preis();
        if (preis == null || preis.signum() == 0) {
            return nichtZugeordnet(ZuordnungsHinweise.KEIN_BELEG);
        }
        LieferantenArtikelPreise zeile = new LieferantenArtikelPreise();
        zeile.setArtikel(artikel);
        zeile.setLieferant(lieferant);
        zeile.setExterneArtikelnummer(nummer);
        zeile.setPreis(preis);
        zeile.setQuelle(n.beleg().quelle());
        zeile.setPreisAenderungsdatum(n.beleg().datum());
        zeile.setNotiz(belegnotiz(n.beleg().belegnummer()));
        zeile.setAktuell(true);
        preise.save(zeile);
        return new ArtikelnummerZuordnungErgebnisDto(true, true, preis, null);
    }

    /** Fall „Artikel hat schon einen Preis“: Nummer umstellen, dann die Belege nachziehen. */
    private ArtikelnummerZuordnungErgebnisDto stelleUm(List<LieferantenArtikelPreise> bisher, String nummer,
            List<Long> belegIds, String schluessel, Optional<NeuesterPreis> neuester) {
        LieferantenArtikelPreise alt = bisher.get(0);
        // Altdaten mit mehreren aktuellen Ständen: nur der jüngste bleibt Grundlage.
        bisher.stream().skip(1).forEach(p -> p.setAktuell(false));
        LieferantenArtikelPreise umgestellt = alt.neuerPreisstand(alt.getPreis(), alt.getQuelle());
        umgestellt.setExterneArtikelnummer(nummer);
        // Altes Preisdatum behalten, damit jüngere Belege danach gewinnen.
        umgestellt.setPreisAenderungsdatum(alt.getPreisAenderungsdatum());
        umgestellt.setNotiz(kuerze(alt.getExterneArtikelnummer() == null || alt.getExterneArtikelnummer().isBlank()
                ? "Artikelnummer zugeordnet"
                : "Artikelnummer geändert, vorher " + alt.getExterneArtikelnummer().trim()));
        preise.saveAll(bisher);
        preise.save(umgestellt);
        preise.flush();

        if (neuester.isPresent() && neuester.get().umrechnung().einheitenWiderspruch()) {
            return new ArtikelnummerZuordnungErgebnisDto(true, false, null,
                    widerspruch(neuester.get(), alt.getArtikel()) + " " + ZuordnungsHinweise.PREIS_BLEIBT);
        }
        int uebernommen = 0;
        for (Long id : belegIds) {
            uebernommen += belegPreisUebernahme.uebernimm(id, schluessel).uebernommen();
        }
        if (uebernommen > 0) {
            BigDecimal jetzt = preise.sperreAktuelle(
                    alt.getArtikel().getId(), alt.getLieferant().getId()).get(0).getPreis();
            return new ArtikelnummerZuordnungErgebnisDto(true, true, jetzt, null);
        }
        return new ArtikelnummerZuordnungErgebnisDto(true, false, null, warumNicht(umgestellt, neuester));
    }

    private static String warumNicht(LieferantenArtikelPreise stand, Optional<NeuesterPreis> neuester) {
        if (neuester.isEmpty() || neuester.get().umrechnung().preis() == null) {
            return ZuordnungsHinweise.KEIN_PREIS;
        }
        NeuesterPreis n = neuester.get();
        if (stand.getPreis() != null && stand.getPreis().compareTo(n.umrechnung().preis()) == 0) {
            return ZuordnungsHinweise.SCHON_EINGETRAGEN;
        }
        if (stand.getPreisAenderungsdatum() != null && !n.beleg().datum().after(stand.getPreisAenderungsdatum())) {
            return ZuordnungsHinweise.GESPEICHERT_NEUER;
        }
        return ZuordnungsHinweise.KEIN_PREIS;
    }

    private static String widerspruch(NeuesterPreis n, Artikel artikel) {
        return ZuordnungsHinweise.einheitenWiderspruch(n.beleg().typ(), n.umrechnung().belegEinheit(),
                artikel.getVerrechnungseinheit());
    }

    /** Alle Belege mit dieser Nummer, älteste zuerst, blockweise gelesen. */
    private List<Long> belegIds(Long lieferantId, Set<LieferantDokumentTyp> preisTypen, String schluessel) {
        if (preisTypen.isEmpty()) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        for (int seite = 0;; seite++) {
            List<Long> block = belege.findeBelegeMitArtikelnummer(lieferantId, preisTypen, schluessel,
                    PageRequest.of(seite, BLOCK));
            ids.addAll(block);
            if (block.size() < BLOCK) {
                return ids;
            }
        }
    }

    /** Letzte Position mit dieser Nummer im neuesten Beleg. */
    private Optional<NeuesterPreis> neuesterPreis(List<Long> belegIds, String schluessel, Artikel artikel) {
        if (belegIds.isEmpty()) {
            return Optional.empty();
        }
        return belegPreisUebernahme.lade(belegIds.get(belegIds.size() - 1), schluessel)
                .filter(b -> !b.positionen().isEmpty())
                .map(b -> new NeuesterPreis(b, PreisUebernahmeService.rechneUm(
                        b.positionen().get(b.positionen().size() - 1), artikel.getVerrechnungseinheit())));
    }

    private Lieferanten lieferant(Long lieferantId) {
        return (lieferantId == null ? Optional.<Lieferanten>empty() : lieferanten.findById(lieferantId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lieferant nicht gefunden."));
    }

    private Artikel artikel(Long artikelId) {
        if (artikelId == null || artikelId <= 0) {
            throw new UngueltigeEingabeException("Artikel nicht gefunden.");
        }
        return artikelRepository.findById(artikelId)
                .orElseThrow(() -> new UngueltigeEingabeException("Artikel nicht gefunden."));
    }

    /** @return die Nummer getrimmt; 1 … {@value #MAX_LAENGE} Zeichen, sonst 400 */
    static String pruefeNummer(String roh) {
        String nummer = roh == null ? "" : roh.trim();
        if (nummer.isEmpty() || nummer.length() > MAX_LAENGE) {
            throw new UngueltigeEingabeException("Bitte eine Artikelnummer angeben.");
        }
        return nummer;
    }

    private static String belegnotiz(String belegnummer) {
        return belegnummer == null || belegnummer.isBlank() ? null : kuerze("Beleg " + belegnummer.trim());
    }

    private static String kuerze(String text) {
        return text.length() > NOTIZ_MAX_LAENGE ? text.substring(0, NOTIZ_MAX_LAENGE) : text;
    }
}
