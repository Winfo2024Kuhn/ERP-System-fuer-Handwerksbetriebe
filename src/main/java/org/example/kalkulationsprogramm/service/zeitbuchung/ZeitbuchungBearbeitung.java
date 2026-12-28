package org.example.kalkulationsprogramm.service.zeitbuchung;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.ArbeitsgangStundensatz;
import org.example.kalkulationsprogramm.domain.BuchungsTyp;
import org.example.kalkulationsprogramm.domain.ErfassungsQuelle;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektProduktkategorie;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.ArbeitsgangRepository;
import org.example.kalkulationsprogramm.repository.ArbeitsgangStundensatzRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.ZeitbuchungAuditService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Nachtragen, Ändern und Stornieren von Zeitbuchungen am PC, GoBD-konform: jede Änderung erhöht erst
 * die Version und schreibt dann den Verlauf ({@link ZeitbuchungAuditService}), Buchung und Protokoll
 * in einer Transaktion. Ein festgeschriebener Monat ist gesperrt ({@link MonatFestgeschrieben}), beim Verschieben
 * der alte wie der neue. Danach wird der MonatsSaldo-Zwischenspeicher des Monats verworfen, bei einem Monatswechsel
 * der beider Monate.
 *
 * <p>Jede Methode bekommt das {@link ZeitkorrekturRecht} des Angemeldeten: Ohne Admin-Rolle sind nur Zeiten von
 * heute erlaubt (403), geprüft am alten und am neuen Stand. Der festgeschriebene Monat geht je Stand vor. Bei
 * Ablehnung wird nichts gespeichert und nichts protokolliert.</p>
 *
 * <p>Stundensatz einer Buchung: Satz des Buchungsjahres (jüngste ID), sonst der Satz des nächsten
 * späteren Jahres, sonst der neueste überhaupt. (Der Stundensatz-Rechner nutzt mit
 * {@code service/verrechnungslohn/GeltenderSatz} bewusst eine andere Reihenfolge.)</p>
 *
 * <p>Das Handy stempelt mit Sekunden, der PC schickt HH:mm: Überlappungen unter einer Minute mit der
 * Nachbarbuchung schließt {@link ZeitenAnschluss} vor Stundenrechnung und Protokoll. Größere bleiben
 * erlaubt.</p>
 *
 * <p>Den Bearbeiter (angemeldeter Benutzer) und die Antwort bestimmt der
 * {@code ZeitbuchungController}; aus dem früheren {@code ZeitverwaltungController} ausgelagert
 * (Issue #451).</p>
 */
@Service
@RequiredArgsConstructor
public class ZeitbuchungBearbeitung {

    public static final String ENDE_VOR_BEGINN = "Das Ende der Buchung muss nach dem Beginn liegen. "
            + "Buchungen über Mitternacht bitte auf zwei Tage aufteilen.";
    public static final String MONAT_FESTGESCHRIEBEN =
            "Dieser Monat ist schon abgeschlossen. Setz zuerst den Monatsabschluss zurück.";
    static final String STANDARD_STORNOGRUND = "Manuelle Löschung im Büro";

    /** Der Monat der Buchung ist festgeschrieben; der Controller antwortet mit 409. */
    public static class MonatFestgeschrieben extends RuntimeException {
        MonatFestgeschrieben() {
            super(MONAT_FESTGESCHRIEBEN);
        }
    }

    private final ZeitbuchungRepository zeitbuchungRepository;
    private final MitarbeiterRepository mitarbeiterRepository;
    private final ProjektRepository projektRepository;
    private final ArbeitsgangStundensatzRepository arbeitsgangStundensatzRepository;
    private final ArbeitsgangRepository arbeitsgangRepository;
    private final ZeitbuchungAuditService auditService;
    private final MonatsSaldoService monatsSaldoService;

    /**
     * Legt eine Buchung an (Felder wie im Request des PC-Frontends). {@code projektId} ist für Arbeit
     * Pflicht, {@code -1} heißt „kein Projekt“ (Pause). Die gespeicherten Zeiten können um Sekunden von der
     * Eingabe abweichen, siehe {@link #neueZeiten}.
     */
    @Transactional
    public Zeitbuchung nachtragen(Map<String, Object> data, Mitarbeiter bearbeiter, ZeitkorrekturRecht recht) {
        Zeitbuchung buchung = neueBuchungAus(data);
        neueZeiten(buchung, data).setzeAn(buchung);
        pruefeEndeNachBeginn(buchung);
        berechneStunden(buchung);
        pruefeMonatOffen(buchung);
        recht.pruefe(buchung.getStartZeit(), buchung.getEndeZeit());

        // GoBD-Felder der Erfassung wie in der Handy-App
        buchung.setErfasstVon(bearbeiter);
        buchung.setErfasstAm(LocalDateTime.now());
        buchung.setErfasstVia(ErfassungsQuelle.DESKTOP);
        buchung.setVersion(1);

        Zeitbuchung saved = zeitbuchungRepository.save(buchung);
        // Version 1 protokollieren – sonst beginnt die Historie erst mit der ersten Änderung.
        auditService.protokolliereErstellung(saved, bearbeiter, ErfassungsQuelle.DESKTOP);
        monatsSaldoService.invalidiereFuerDateTime(saved.getMitarbeiter().getId(), saved.getStartZeit());
        return saved;
    }

    private Zeitbuchung neueBuchungAus(Map<String, Object> data) {
        Zeitbuchung buchung = new Zeitbuchung();
        BuchungsTyp typ = typAus(data.get("typ"));
        buchung.setTyp(typ);

        if (data.containsKey("mitarbeiterId")) {
            Long mitarbeiterId = alsLong(data.get("mitarbeiterId"));
            buchung.setMitarbeiter(mitarbeiterRepository.findById(mitarbeiterId)
                    .orElseThrow(() -> new IllegalArgumentException("Mitarbeiter nicht gefunden: " + mitarbeiterId)));
        }
        if (data.get("projektId") != null) {
            Long projektId = alsLong(data.get("projektId"));
            if (projektId > 0) {
                buchung.setProjekt(ladeProjekt(projektId));
            }
        } else if (typ != BuchungsTyp.PAUSE) {
            throw new IllegalArgumentException("projektId ist erforderlich für Arbeitsbuchungen");
        }
        if (data.get("arbeitsgangId") != null) {
            // Buchungsjahr aus dem Request: buchung.getStartZeit() ist hier noch leer
            int buchungsJahr = data.get("startZeit") != null
                    ? LocalDateTime.parse((String) data.get("startZeit")).getYear()
                    : LocalDate.now().getYear();
            setzeArbeitsgang(buchung, alsLong(data.get("arbeitsgangId")), buchungsJahr);
        }
        if (data.get("produktkategorieId") != null) {
            waehleProduktkategorie(buchung.getProjekt(), alsLong(data.get("produktkategorieId")))
                    .ifPresent(buchung::setProjektProduktkategorie);
        }
        if (data.containsKey("notiz")) {
            buchung.setNotiz((String) data.get("notiz"));
        }
        return buchung;
    }

    /**
     * Ändert eine Buchung; nur die im Request enthaltenen Felder. Bei Pausen heißt {@code projektId -1} „kein
     * Projekt“. 404, wenn es die Buchung nicht gibt.
     */
    @Transactional
    public Zeitbuchung aendern(Long id, Map<String, Object> data, String aenderungsgrund, Mitarbeiter bearbeiter,
            ZeitkorrekturRecht recht) {
        Zeitbuchung buchung = zeitbuchungRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Diese Zeitbuchung gibt es nicht mehr."));
        pruefeMonatOffen(buchung);
        // Alter und neuer Stand: sonst ließe sich eine alte Buchung auf heute holen oder eine heutige wegschieben.
        recht.pruefe(buchung.getStartZeit(), buchung.getEndeZeit());
        LocalDateTime alterBeginn = buchung.getStartZeit();
        Zeiten neu = neueZeiten(buchung, data);
        // Vor dem Setzen prüfen: Die Monatsprüfung fragt die Datenbank ab (Auto-Flush, siehe neueZeiten).
        if (!gleicherMonat(alterBeginn, neu.beginn())) {
            pruefeMonatOffen(buchung.getMitarbeiter(), neu.beginn());
        }
        recht.pruefe(neu.beginn(), neu.ende());
        neu.setzeAn(buchung);
        uebernehmeUebrigeFelder(buchung, data);

        // Der Prüffall ist erledigt: Ein Mensch hat die Buchung angefasst, die geschätzte Endezeit
        // des Auto-Stops ist damit abgenickt oder korrigiert (nicht mehr in der Glocke).
        buchung.setAutomatischBeendet(false);
        // Erst Version erhöhen, dann protokollieren (sonst Unique-Constraint-Fehler im Verlauf)
        buchung.markiereAlsGeaendert(bearbeiter);
        auditService.protokolliereAenderung(buchung, bearbeiter, ErfassungsQuelle.DESKTOP, aenderungsgrund);

        Zeitbuchung saved = zeitbuchungRepository.save(buchung);
        Long mitarbeiterId = buchung.getMitarbeiter().getId();
        monatsSaldoService.invalidiereFuerDateTime(mitarbeiterId, buchung.getStartZeit());
        if (!gleicherMonat(alterBeginn, buchung.getStartZeit())) {
            monatsSaldoService.invalidiereFuerDateTime(mitarbeiterId, alterBeginn);
        }
        return saved;
    }

    /** Übernimmt die Felder des Requests in dieser Reihenfolge; Produktkategorie erst nach dem Projektwechsel. */
    private void uebernehmeUebrigeFelder(Zeitbuchung buchung, Map<String, Object> data) {
        if (data.containsKey("notiz")) {
            buchung.setNotiz((String) data.get("notiz"));
        }
        if (data.get("projektId") != null) {
            Long projektId = alsLong(data.get("projektId"));
            // Pausen kommen wie beim Nachtragen mit -1; Arbeit darf ihr Projekt nicht still verlieren
            boolean ohneProjekt = projektId <= 0 && buchung.getTyp() == BuchungsTyp.PAUSE;
            buchung.setProjekt(ohneProjekt ? null : ladeProjekt(projektId));
            // Bei Projektwechsel: Produktkategorie zurücksetzen (wird unten ggf. neu gesetzt)
            buchung.setProjektProduktkategorie(null);
        }
        if (data.get("arbeitsgangId") != null) {
            int buchungsJahr = buchung.getStartZeit() != null
                    ? buchung.getStartZeit().getYear()
                    : LocalDate.now().getYear();
            setzeArbeitsgang(buchung, alsLong(data.get("arbeitsgangId")), buchungsJahr);
        }
        pruefeEndeNachBeginn(buchung);
        berechneStunden(buchung);
        if (data.containsKey("produktkategorieId")) {
            aendereProduktkategorie(buchung, data.get("produktkategorieId"));
        }
    }

    /** Beginn und Ende, wie sie gespeichert werden sollen. */
    private record Zeiten(LocalDateTime beginn, LocalDateTime ende) {
        void setzeAn(Zeitbuchung buchung) {
            buchung.setStartZeit(beginn);
            buchung.setEndeZeit(ende);
        }
    }

    /**
     * Bestimmt Beginn und Ende aus {@code startZeit} und {@code endeZeit}, soweit sie im Request stehen; ein
     * fehlendes Feld behält den gespeicherten Wert samt Sekunden, {@code endeZeit: null} leert das Ende. Nur die
     * gesendeten Zeiten rücken bei Überlappungen unter einer Minute an den Nachbarn heran ({@link ZeitenAnschluss}).
     *
     * <p>Ändert die Buchung noch nicht. Erst abfragen und prüfen, dann setzen: Eine Abfrage nach dem Setzen schriebe
     * einen halbfertigen Stand per Auto-Flush und könnte den eindeutigen Beginn je Mitarbeiter verletzen.</p>
     */
    private Zeiten neueZeiten(Zeitbuchung buchung, Map<String, Object> data) {
        boolean beginnGesendet = data.containsKey("startZeit");
        boolean endeGesendet = data.containsKey("endeZeit");
        LocalDateTime beginn = beginnGesendet
                ? LocalDateTime.parse((String) data.get("startZeit")) : buchung.getStartZeit();
        LocalDateTime ende = endeGesendet ? zeitOderNull(data.get("endeZeit")) : buchung.getEndeZeit();

        if (buchung.getMitarbeiter() != null && beginn != null) {
            if (beginnGesendet) {
                beginn = ZeitenAnschluss.beginn(beginn, ende,
                        nachbarn(buchung, beginn, beginn.plus(ZeitenAnschluss.GRENZE)));
            }
            if (endeGesendet && ende != null) {
                ende = ZeitenAnschluss.ende(beginn, ende,
                        nachbarn(buchung, ende.minus(ZeitenAnschluss.GRENZE), ende));
            }
        }
        return new Zeiten(beginn, ende);
    }

    /** Andere Buchungen des Mitarbeiters, die [von, bis) berühren. */
    private List<Zeitbuchung> nachbarn(Zeitbuchung buchung, LocalDateTime von, LocalDateTime bis) {
        return zeitbuchungRepository.findUeberlappende(buchung.getMitarbeiter().getId(), von, bis).stream()
                .filter(n -> !n.getId().equals(buchung.getId()))
                .toList();
    }

    private static LocalDateTime zeitOderNull(Object wert) {
        return wert != null ? LocalDateTime.parse((String) wert) : null;
    }

    /**
     * Storniert eine Buchung: neue Version mit Storno im Verlauf, dann löschen. Ohne Grund gilt
     * „Manuelle Löschung im Büro“. Eine unbekannte ID wird ohne Protokoll gelöscht (kein Fehler).
     */
    @Transactional
    public void stornieren(Long id, String grund, Mitarbeiter bearbeiter, ZeitkorrekturRecht recht) {
        String stornogrund = grund == null || grund.isBlank() ? STANDARD_STORNOGRUND : grund;
        Zeitbuchung buchung = zeitbuchungRepository.findById(id).orElse(null);
        Long mitarbeiterId = null;
        LocalDateTime startZeit = null;
        if (buchung != null) {
            mitarbeiterId = buchung.getMitarbeiter().getId();
            startZeit = buchung.getStartZeit();
            if (mitarbeiterId != null && monatFestgeschrieben(mitarbeiterId, startZeit)) {
                throw new MonatFestgeschrieben();
            }
            recht.pruefe(startZeit, null);
            // Erst Version erhöhen, dann Storno protokollieren
            buchung.markiereAlsGeaendert(bearbeiter);
            zeitbuchungRepository.save(buchung);
            auditService.protokolliereStorno(buchung, bearbeiter, ErfassungsQuelle.DESKTOP, stornogrund);
        }
        zeitbuchungRepository.deleteById(id);
        if (mitarbeiterId != null && startZeit != null) {
            monatsSaldoService.invalidiereFuerDateTime(mitarbeiterId, startZeit);
        }
    }

    /**
     * Buchungen über Mitternacht gibt es nicht: Ein Ende vor (oder gleich) dem Beginn ergäbe eine
     * negative Dauer am selben Tag. Die Ausnahme rollt die Transaktion samt gesetzter Felder zurück.
     */
    private static void pruefeEndeNachBeginn(Zeitbuchung buchung) {
        if (buchung.getStartZeit() != null && buchung.getEndeZeit() != null
                && !buchung.getEndeZeit().isAfter(buchung.getStartZeit())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ENDE_VOR_BEGINN);
        }
    }

    private void pruefeMonatOffen(Zeitbuchung buchung) {
        pruefeMonatOffen(buchung.getMitarbeiter(), buchung.getStartZeit());
    }

    private void pruefeMonatOffen(Mitarbeiter mitarbeiter, LocalDateTime beginn) {
        if (mitarbeiter != null && monatFestgeschrieben(mitarbeiter.getId(), beginn)) {
            throw new MonatFestgeschrieben();
        }
    }

    private static boolean gleicherMonat(LocalDateTime a, LocalDateTime b) {
        return a != null && b != null && YearMonth.from(a).equals(YearMonth.from(b));
    }

    private boolean monatFestgeschrieben(Long mitarbeiterId, LocalDateTime startZeit) {
        return startZeit != null && monatsSaldoService.isMonatFestgeschrieben(
                mitarbeiterId, startZeit.getYear(), startZeit.getMonthValue());
    }

    /** anzahlInStunden aus Start und Ende (Minuten / 60, zwei Stellen, kaufmännisch gerundet). */
    private static void berechneStunden(Zeitbuchung buchung) {
        if (buchung.getStartZeit() != null && buchung.getEndeZeit() != null) {
            long minuten = Duration.between(buchung.getStartZeit(), buchung.getEndeZeit()).toMinutes();
            buchung.setAnzahlInStunden(BigDecimal.valueOf(minuten)
                    .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP));
        }
    }

    /** Arbeitsgang und geltenden Stundensatz setzen (Reihenfolge siehe Klassenkommentar). */
    private void setzeArbeitsgang(Zeitbuchung buchung, Long arbeitsgangId, int buchungsJahr) {
        Optional<ArbeitsgangStundensatz> stundensatz =
                arbeitsgangStundensatzRepository.findTopByArbeitsgangIdAndJahrOrderByIdDesc(arbeitsgangId, buchungsJahr);
        if (stundensatz.isEmpty()) {
            stundensatz = arbeitsgangStundensatzRepository
                    .findTopByArbeitsgangIdAndJahrGreaterThanEqualOrderByJahrAsc(arbeitsgangId, buchungsJahr);
        }
        if (stundensatz.isEmpty()) {
            stundensatz = arbeitsgangStundensatzRepository.findTopByArbeitsgangIdOrderByJahrDesc(arbeitsgangId);
        }
        stundensatz.ifPresent(buchung::setArbeitsgangStundensatz);
        arbeitsgangRepository.findById(arbeitsgangId).ifPresent(buchung::setArbeitsgang);
    }

    /**
     * Beim Ändern: {@code null} setzt die Kategorie zurück; eine ID, die das Projekt nicht hat, ebenso.
     * Hat die Buchung kein Projekt (oder das Projekt keine Kategorien), bleibt sie unverändert.
     */
    private static void aendereProduktkategorie(Zeitbuchung buchung, Object produktkategorieId) {
        if (produktkategorieId == null) {
            buchung.setProjektProduktkategorie(null);
        } else if (buchung.getProjekt() != null && buchung.getProjekt().getProjektProduktkategorien() != null) {
            buchung.setProjektProduktkategorie(
                    waehleProduktkategorie(buchung.getProjekt(), alsLong(produktkategorieId)).orElse(null));
        }
    }

    /** Die Kategorie des Projekts mit dieser Produktkategorie-ID. */
    private static Optional<ProjektProduktkategorie> waehleProduktkategorie(Projekt projekt, Long produktkategorieId) {
        if (projekt == null || projekt.getProjektProduktkategorien() == null) {
            return Optional.empty();
        }
        return projekt.getProjektProduktkategorien().stream()
                .filter(pk -> pk.getProduktkategorie() != null
                        && pk.getProduktkategorie().getId().equals(produktkategorieId))
                .findFirst();
    }

    private Projekt ladeProjekt(Long projektId) {
        return projektRepository.findById(projektId)
                .orElseThrow(() -> new IllegalArgumentException("Projekt nicht gefunden: " + projektId));
    }

    private static BuchungsTyp typAus(Object typ) {
        if (typ == null) {
            return BuchungsTyp.ARBEIT;
        }
        try {
            return BuchungsTyp.valueOf(typ.toString());
        } catch (IllegalArgumentException e) {
            return BuchungsTyp.ARBEIT;
        }
    }

    private static Long alsLong(Object wert) {
        return Long.valueOf(wert.toString());
    }
}
