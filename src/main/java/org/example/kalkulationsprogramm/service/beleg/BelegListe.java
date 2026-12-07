package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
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
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Belegliste der Seite „Belege &amp; Kasse“: Ansicht (Reiter Eingang/Alle), Suche und Seitenschnitt laufen
 * in einer Datenbankabfrage, dazu der Zähler für den Reiter „Eingang“. Die Umwandlung
 * ins DTO übernimmt {@link BelegService#toListenDto}; alles, was sie je Zeile bräuchte
 * (Eingangsrechnungen, Bezeichnungen der KI-Vorschläge für Kostenstelle/Sachkonto), wird je
 * Seite einmal geladen und als {@link BelegListenZusatz} übergeben – keine Abfrage je Beleg.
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
     * @throws UngueltigeEingabeException bei unbekannter Ansicht oder zu langem Suchbegriff (Meldung für Nutzer)
     */
    @Transactional(readOnly = true)
    public Seite<BelegDto.Response> seite(String ansicht, String suche, int seite, int groesse) {
        BelegAnsicht a = BelegAnsicht.aus(ansicht);
        String muster = suchmuster(suche);
        Page<Beleg> treffer = belegRepository.findeListe(a.nurNeue(), a.ohneVerworfene(), muster,
                SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, Sort.unsorted()));
        List<Beleg> zeilen = treffer.getContent();
        BelegListenZusatz zusatz = new BelegListenZusatz(eingangsrechnungen(zeilen),
                bezeichnungen(zeilen, Beleg::getKiVorgeschlagenerKostenstelleId, kostenstelleRepository::findAllById,
                        Kostenstelle::getId, Kostenstelle::getBezeichnung),
                bezeichnungen(zeilen, Beleg::getKiVorgeschlagenerSachkontoId, sachkontoRepository::findAllById,
                        Sachkonto::getId, Sachkonto::getBezeichnung));
        return Seite.aus(treffer, b -> belegService.toListenDto(b, zusatz));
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
            throw new UngueltigeEingabeException("Der Suchbegriff ist zu lang (höchstens 100 Zeichen).");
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

    /** Bezeichnungen der KI-vorgeschlagenen Kostenstellen bzw. Sachkonten der Seite, eine Abfrage. */
    private static <E> Map<Long, String> bezeichnungen(List<Beleg> belege, Function<Beleg, Long> vorschlag,
            Function<List<Long>, List<E>> laden, Function<E, Long> id, Function<E, String> bezeichnung) {
        List<Long> ids = belege.stream().map(vorschlag).filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return laden.apply(ids).stream().filter(e -> bezeichnung.apply(e) != null)
                .collect(Collectors.toMap(id, bezeichnung, (a, b) -> a));
    }
}
