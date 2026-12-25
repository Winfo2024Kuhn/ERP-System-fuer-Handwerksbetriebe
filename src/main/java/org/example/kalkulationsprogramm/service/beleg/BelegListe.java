package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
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
import java.util.stream.Collectors;

/**
 * Belegliste der Seite „Belege &amp; Kasse“: Ansicht (Reiter Eingang/Alle), Suche und Seitenschnitt laufen
 * in einer Datenbankabfrage, dazu der Zähler für den Reiter „Eingang“. Die Umwandlung
 * ins DTO übernimmt {@link BelegMapper#toListenDto}; alles, was sie je Zeile bräuchte
 * (Eingangsrechnungen, Bezeichnungen der KI-Vorschläge fürs Sachkonto), wird je
 * Seite einmal geladen und als {@link BelegListenZusatz} übergeben – keine Abfrage je Beleg.
 */
@Service
@RequiredArgsConstructor
public class BelegListe {

    /** Längster erlaubter Suchbegriff. */
    static final int MAX_SUCHE = 100;

    private final BelegRepository belegRepository;
    private final LieferantDokumentRepository lieferantDokumentRepository;
    private final SachkontoRepository sachkontoRepository;
    private final BelegMapper mapper;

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
                sachkontoBezeichnungen(zeilen));
        return Seite.aus(treffer, b -> mapper.toListenDto(b, zusatz));
    }

    /** Belege mit Status NEU – Zahl am Reiter „Eingang“. */
    @Transactional(readOnly = true)
    public long anzahlEingang() {
        return belegRepository.countByStatus(BelegStatus.NEU);
    }

    /** Muster für {@code LIKE} (maskiert, klein) oder {@code null} ohne Suche. */
    static String suchmuster(String suche) {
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
            if (d.getGeschaeftsdaten() != null && BelegMapper.istEingangsrechnung(d)) {
                ergebnis.putIfAbsent(d.getBeleg().getId(), d.getGeschaeftsdaten());
            }
        }
        return ergebnis;
    }

    /** Bezeichnungen der KI-vorgeschlagenen Sachkonten der Seite, eine Abfrage. */
    private Map<Long, String> sachkontoBezeichnungen(List<Beleg> belege) {
        List<Long> ids = belege.stream().map(Beleg::getKiVorgeschlagenerSachkontoId).filter(Objects::nonNull)
                .distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return sachkontoRepository.findAllById(ids).stream().filter(s -> s.getBezeichnung() != null)
                .collect(Collectors.toMap(Sachkonto::getId, Sachkonto::getBezeichnung, (a, b) -> a));
    }
}
