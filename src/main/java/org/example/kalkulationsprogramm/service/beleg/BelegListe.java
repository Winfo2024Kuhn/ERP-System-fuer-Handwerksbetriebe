package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.util.LikeMuster;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Beleglisten der Seiten „Kasse“ und „Belege“ ({@link BelegAnsicht}): Ansicht, Suche und Seitenschnitt laufen in einer
 * Datenbankabfrage, dazu die Zähler für das, was noch zu prüfen ist. Alles, was die Umwandlung ins DTO
 * ({@link BelegMapper#toListenDto}) je Zeile bräuchte, lädt {@link BelegZusatzLader} je Seite einmal.
 */
@Service
@RequiredArgsConstructor
public class BelegListe {

    /** Längster erlaubter Suchbegriff. */
    static final int MAX_SUCHE = 100;

    private final BelegRepository belegRepository;
    private final BelegZusatzLader zusatz;
    private final BelegMapper mapper;

    /**
     * @param ansicht {@code bar}, {@code rechnungen}, {@code bons}, {@code kassenbons} oder {@code ohnedatum}
     *                (Groß-/Kleinschreibung egal)
     * @param suche   Teil von Belegnummer, Beschreibung, Lieferant, KI-Lieferant oder Dateiname; leer = alle
     * @throws UngueltigeEingabeException bei unbekannter Ansicht oder zu langem Suchbegriff (Meldung für Nutzer)
     */
    @Transactional(readOnly = true)
    public Seite<BelegDto.Response> seite(String ansicht, String suche, int seite, int groesse) {
        BelegAnsicht gewaehlt = BelegAnsicht.aus(ansicht);
        String muster = suchmuster(suche);
        Pageable schnitt = SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, Sort.unsorted());
        Page<Beleg> treffer = switch (gewaehlt) {
            case BAR -> belegRepository.findeUngeprueft(true, false, muster, schnitt);
            case RECHNUNGEN -> belegRepository.findeUngeprueft(false, false, muster, schnitt);
            case BONS -> belegRepository.findeUngeprueft(false, true, muster, schnitt);
            case KASSENBONS -> belegRepository.findeKassenbons(muster, schnitt);
            case OHNEDATUM -> belegRepository.findeOhneDatum(muster, schnitt);
        };
        BelegListenZusatz geladen = zusatz.lade(treffer.getContent());
        return Seite.aus(treffer, b -> mapper.toListenDto(b, geladen));
    }

    /** Was noch zu prüfen ist: ungeprüfte Belege ohne schon abgelegte Lieferscheine, je Ansicht gezählt. */
    @Transactional(readOnly = true)
    public BelegDto.AnzahlEingang anzahlEingang() {
        return belegRepository.zaehleUngeprueft();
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
}
