package org.example.kalkulationsprogramm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

import org.example.kalkulationsprogramm.domain.Artikel;
import org.example.kalkulationsprogramm.domain.Kategorie;
import org.example.kalkulationsprogramm.repository.KategorieRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Welcher Aufschlag auf den Einkaufspreis gilt. Die Regel ist <b>„das Genauere gewinnt“</b>: erst der Aufschlag am <b>Artikel</b>, sonst der der
 * <b>Kategorie</b> (hat sie keinen, der der nächsten Oberkategorie), sonst der <b>allgemeine</b> Aufschlag. Ist nirgends einer eingestellt, gibt es keinen,
 * und die Position zeigt den Einkaufspreis mit dem Hinweis „ohne Aufschlag“ (wie bisher).
 */
@Service
@RequiredArgsConstructor
public class AufschlagService {

    static final String ALLGEMEIN_SCHLUESSEL = "kalkulation.aufschlag.allgemein";
    /** Wie beim Aufschlag am Artikel: höchstens 999,99 Prozent. */
    static final BigDecimal MAX_PROZENT = new BigDecimal("999.99");
    /** Zahlen wie 1e-100000000 liegen im erlaubten Bereich, das Runden würde aber sehr lange rechnen. */
    private static final int MAX_SKALA = 10;
    private static final int MAX_TIEFE = 30;

    private final SystemSettingsService einstellungen;
    private final KategorieRepository kategorien;

    public enum Quelle { ARTIKEL, KATEGORIE, ALLGEMEIN, KEINER }

    /** Der geltende Aufschlag und woher er kommt; {@code quellenName} ist bei einer Kategorie deren Name. */
    public record Wirksam(BigDecimal prozent, Quelle quelle, String quellenName) { }

    /** Eine Kategorie mit ihrem <b>eigenen</b> Aufschlag; {@code prozent} leer = keiner. Was von oben geerbt wird, bildet die Oberfläche im Ordnerbaum. */
    public record KategorieZeile(Integer id, Integer oberkategorieId, String name, BigDecimal prozent) { }

    public record Uebersicht(BigDecimal allgemein, List<KategorieZeile> kategorien) { }

    /** Was gespeichert werden soll. {@code allgemein} leer = unverändert; {@code kategorien} enthält nur die geänderten (leer = keine). */
    public record Aenderungen(AllgemeinAenderung allgemein, List<KategorieAenderung> kategorien) { }

    /** {@code prozent} leer löscht den allgemeinen Aufschlag. */
    public record AllgemeinAenderung(BigDecimal prozent) { }

    /** {@code prozent} leer = kein eigener Aufschlag mehr. */
    public record KategorieAenderung(Integer id, BigDecimal prozent) { }

    @Transactional(readOnly = true)
    public Wirksam wirksamer(Artikel artikel) {
        return wirksamer(artikel, this::allgemein);
    }

    /**
     * Für Listen: Der allgemeine Aufschlag wird nur einmal gelesen und für alle Artikel der Liste verwendet, statt je Zeile neu aus den Einstellungen.
     * Gedacht für die Dauer einer Anfrage, nicht zum Aufheben.
     */
    public Function<Artikel, Wirksam> fuerListe() {
        BigDecimal[] gemerkt = new BigDecimal[1];
        boolean[] gelesen = {false};
        Supplier<BigDecimal> einmal = () -> {
            if (!gelesen[0]) {
                gemerkt[0] = allgemein();
                gelesen[0] = true;
            }
            return gemerkt[0];
        };
        return artikel -> wirksamer(artikel, einmal);
    }

    private Wirksam wirksamer(Artikel artikel, Supplier<BigDecimal> allgemein) {
        if (artikel == null) {
            return new Wirksam(null, Quelle.KEINER, null);
        }
        if (artikel.getVerkaufsaufschlagProzent() != null) {
            return new Wirksam(artikel.getVerkaufsaufschlagProzent(), Quelle.ARTIKEL, null);
        }
        return ausKategorieOderAllgemein(artikel.getKategorie(), allgemein);
    }

    @Transactional(readOnly = true)
    public BigDecimal allgemein() {
        String wert = einstellungen.get(ALLGEMEIN_SCHLUESSEL, "");
        if (wert == null || wert.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(wert.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Alle Kategorien, ohne Seiten: Der Ordnerbaum braucht sie alle, und ihre Zahl ist fachlich begrenzt. */
    @Transactional(readOnly = true)
    public Uebersicht uebersicht() {
        List<KategorieZeile> zeilen = kategorien.findAlleAufschlagZeilen().stream()
                .map(z -> new KategorieZeile(z.id(), z.oberkategorieId(), name(z.id(), z.beschreibung()), z.prozent()))
                .sorted(Comparator.comparing((KategorieZeile z) -> z.name().toLowerCase(Locale.ROOT)).thenComparing(KategorieZeile::id))
                .toList();
        return new Uebersicht(allgemein(), zeilen);
    }

    /** Speichert alle Änderungen zusammen oder keine: Erst wird alles geprüft, dann geschrieben. */
    @Transactional
    public Uebersicht speichere(Aenderungen aenderungen) {
        List<KategorieAenderung> jeKategorie = aenderungen.kategorien() == null ? List.of() : aenderungen.kategorien();
        if (aenderungen.allgemein() != null) {
            pruefe(aenderungen.allgemein().prozent());
        }
        Map<Integer, Kategorie> betroffene = pruefeUndLade(jeKategorie);

        if (aenderungen.allgemein() != null) {
            BigDecimal prozent = gerundet(aenderungen.allgemein().prozent());
            einstellungen.save(ALLGEMEIN_SCHLUESSEL, prozent == null ? "" : prozent.toPlainString(), "Allgemeiner Aufschlag in Prozent auf den Einkaufspreis");
        }
        jeKategorie.forEach(a -> betroffene.get(a.id()).setVerkaufsaufschlagProzent(gerundet(a.prozent())));
        kategorien.saveAll(betroffene.values());
        return uebersicht();
    }

    private Map<Integer, Kategorie> pruefeUndLade(List<KategorieAenderung> aenderungen) {
        Set<Integer> ids = new HashSet<>();
        for (KategorieAenderung a : aenderungen) {
            if (a == null || a.id() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bei einem Aufschlag fehlt der Ordner. Lade das Fenster neu.");
            }
            if (!ids.add(a.id())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ein Ordner kommt doppelt vor. Lade das Fenster neu.");
            }
            pruefe(a.prozent());
        }
        Map<Integer, Kategorie> gefunden = new HashMap<>();
        kategorien.findAllById(ids).forEach(k -> gefunden.put(k.getId(), k));
        if (gefunden.size() < ids.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Einen der Ordner gibt es nicht mehr. Deine übrigen Eingaben sind noch da, speichere noch einmal.");
        }
        return gefunden;
    }

    private Wirksam ausKategorieOderAllgemein(Kategorie start, Supplier<BigDecimal> allgemeinQuelle) {
        Set<Integer> gesehen = new HashSet<>();
        Kategorie k = start;
        for (int tiefe = 0; k != null && tiefe < MAX_TIEFE && gesehen.add(k.getId()); tiefe++) {
            if (k.getVerkaufsaufschlagProzent() != null) {
                return new Wirksam(k.getVerkaufsaufschlagProzent(), Quelle.KATEGORIE, name(k.getId(), k.getBeschreibung()));
            }
            k = k.getParentKategorie();
        }
        BigDecimal allgemein = allgemeinQuelle.get();
        return allgemein != null ? new Wirksam(allgemein, Quelle.ALLGEMEIN, null) : new Wirksam(null, Quelle.KEINER, null);
    }

    private static String name(Integer id, String beschreibung) {
        return beschreibung == null || beschreibung.isBlank() ? "Kategorie " + id : beschreibung.strip();
    }

    private static BigDecimal gerundet(BigDecimal prozent) {
        return prozent == null ? null : prozent.setScale(2, RoundingMode.HALF_UP);
    }

    private static void pruefe(BigDecimal prozent) {
        if (prozent != null && (Math.abs((long) prozent.scale()) > MAX_SKALA || prozent.signum() < 0 || prozent.compareTo(MAX_PROZENT) > 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Der Aufschlag muss zwischen 0 und 999,99 Prozent liegen.");
        }
    }
}
