package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.service.BelegService;
import org.example.kalkulationsprogramm.util.LikeMuster;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Belegliste der Seite „Belege &amp; Kasse“: Ansicht (Reiter Eingang/Alle), Suche und Seitenschnitt laufen
 * in einer Datenbankabfrage, dazu der Zähler für den Reiter „Eingang“. Die Umwandlung
 * ins DTO übernimmt {@link BelegService#toListenDto}; alles, was sie je Zeile bräuchte
 * (Eingangsrechnungen, KI-Vorschläge für Kostenstelle/Sachkonto), wird je Seite einmal
 * vorgeladen – keine Abfrage je Beleg.
 */
@Service
@RequiredArgsConstructor
public class BelegListe {

    /** Längster erlaubter Suchbegriff. */
    static final int MAX_SUCHE = 100;

    private final BelegRepository belegRepository;
    private final LieferantDokumentRepository lieferantDokumentRepository;
    private final KostenstelleRepository kostenstelleRepository;
    private final SachkontoRepository sachkontoRepository;
    private final BelegService belegService;

    /**
     * @param ansicht {@code eingang} oder {@code alle} (Groß-/Kleinschreibung egal, leer = alle)
     * @param suche   Teil von Belegnummer, Beschreibung, Lieferant, KI-Lieferant oder Dateiname; leer = alle
     * @throws IllegalArgumentException bei unbekannter Ansicht oder zu langem Suchbegriff (Meldung für Nutzer)
     */
    @Transactional(readOnly = true)
    public Seite<BelegDto.Response> seite(String ansicht, String suche, int seite, int groesse) {
        BelegAnsicht a = BelegAnsicht.aus(ansicht);
        String muster = suchmuster(suche);
        Page<Beleg> treffer = belegRepository.findeListe(a.nurNeue(), a.ohneVerworfene(), muster,
                SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, Sort.unsorted()));
        Map<Long, LieferantGeschaeftsdokument> eingangsrechnungen = eingangsrechnungen(treffer.getContent());
        kiVorschlaegeVorladen(treffer.getContent());
        return Seite.aus(treffer, b -> belegService.toListenDto(b, eingangsrechnungen));
    }

    /** Belege mit Status NEU – Zahl am Reiter „Eingang“. */
    @Transactional(readOnly = true)
    public long anzahlEingang() {
        return belegRepository.countByStatus(BelegStatus.NEU);
    }

    private static String suchmuster(String suche) {
        if (suche == null || suche.isBlank()) {
            return null;
        }
        String begriff = suche.trim();
        if (begriff.length() > MAX_SUCHE) {
            throw new IllegalArgumentException("Der Suchbegriff ist zu lang (höchstens 100 Zeichen).");
        }
        return LikeMuster.enthaelt(begriff);
    }

    private Map<Long, LieferantGeschaeftsdokument> eingangsrechnungen(List<Beleg> belege) {
        Map<Long, LieferantGeschaeftsdokument> ergebnis = new HashMap<>();
        if (belege.isEmpty()) {
            return ergebnis;
        }
        List<Long> ids = belege.stream().map(Beleg::getId).toList();
        for (LieferantDokument d : lieferantDokumentRepository.findByBelegIds(ids)) {
            if (d.getGeschaeftsdaten() != null) {
                ergebnis.putIfAbsent(d.getBeleg().getId(), d.getGeschaeftsdaten());
            }
        }
        return ergebnis;
    }

    /**
     * Die Umwandlung liest die Bezeichnung der KI-Vorschläge über {@code findById}. Einmal
     * gesammelt geladen, liegen sie im Persistenzkontext dieser Transaktion, und
     * {@code findById} fragt nicht mehr je Zeile.
     */
    private void kiVorschlaegeVorladen(List<Beleg> belege) {
        List<Long> kostenstellen = belege.stream().map(Beleg::getKiVorgeschlagenerKostenstelleId)
                .filter(Objects::nonNull).distinct().toList();
        List<Long> sachkonten = belege.stream().map(Beleg::getKiVorgeschlagenerSachkontoId)
                .filter(Objects::nonNull).distinct().toList();
        if (!kostenstellen.isEmpty()) {
            kostenstelleRepository.findAllById(kostenstellen);
        }
        if (!sachkonten.isEmpty()) {
            sachkontoRepository.findAllById(sachkonten);
        }
    }
}
