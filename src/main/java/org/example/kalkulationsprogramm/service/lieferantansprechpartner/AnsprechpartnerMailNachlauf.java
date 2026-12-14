package org.example.kalkulationsprogramm.service.lieferantansprechpartner;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.KiTagesverbrauchRepository;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerAdresse;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.LieferantEmailResolver;
import org.example.kalkulationsprogramm.service.LieferantMailRueckwirkung;
import org.example.kalkulationsprogramm.service.LieferantMailRueckwirkung.Budget;
import org.example.kalkulationsprogramm.service.LieferantMailRueckwirkung.Lauf;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Einmaliger Nachlauf je Installation: Ansprechpartner, die schon vor der rückwirkenden Zuordnung
 * (Lieferanten mit mehreren Domains) eine E-Mail hatten, bekommen nachträglich ihre älteren, noch
 * unzugeordneten Mails – genau nach den Regeln des Backfills beim Anlegen ({@link LieferantMailRueckwirkung}:
 * Firmen-Domain, nur genaue Adresse bei Freemail/Vertreter/eigener oder geteilter Domain, mehrdeutig nichts;
 * Anfrage-Verdacht weg). Danach liest er offene PDF/XML-Anhänge dieser Lieferanten ein.
 *
 * <p><b>Einmal:</b> Erledigt steht als {@link #VERSION} unter {@link #EINSTELLUNG} in {@code system_setting},
 * gesetzt erst nach einem vollständigen Durchlauf.</p>
 *
 * <p><b>Fortschritt:</b> Die Lieferanten laufen aufsteigend nach ID. Nach jedem fertigen Lieferanten steht
 * seine ID unter {@link #FORTSCHRITT}; ein neuer Lauf (nach Neustart, Fehler oder Tagesgrenze) macht beim
 * nächsten weiter. Innerhalb des gerade bearbeiteten Lieferanten steht unter {@link #FORTSCHRITT_MAIL}
 * {@code "lieferantId:mailId"} der zuletzt versuchten Mail – auch wenn ihr Anhang gescheitert ist (z. B.
 * Datei fehlt). So kostet jede Mail höchstens einmal Budget, und ein kaputter Anhang hält den Nachlauf nicht
 * fest. Ein gescheiterter Anhang bleibt offen.</p>
 *
 * <p><b>KI-Kosten:</b> Das Einlesen fragt bei PDFs ohne E-Rechnungs-Daten die KI (Dokument-Analyse). Dafür gibt
 * es sonst keine Tagesgrenze, deshalb zählt der Nachlauf selbst im KI-Tageszähler ({@code ki_tagesverbrauch},
 * Schlüssel {@link #ZAEHLER}) höchstens {@link #MAILS_JE_TAG} Mails mit offenem PDF/XML am Tag. Reine
 * Zuordnungen kosten nichts. Ist die Grenze erreicht, macht der nächste Versuch (nächster Start bzw.
 * nächtlicher Lauf) an der gemerkten Stelle weiter.</p>
 *
 * <p>Geladen wird mit einer Abfrage für alle Ansprechpartner-Adressen; die Mail-Zuordnung wird einmal vorher
 * neu geladen. Jede Mail wird mit einem eigenen kurzen UPDATE zugeordnet (keine lange Transaktion je
 * Lieferant, weil die KI-Analyse Sekunden dauert). Logs nur mit Zählern und IDs.</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AnsprechpartnerMailNachlauf {

    /** Erhöhen, wenn der Nachlauf nach einer Regeländerung noch einmal laufen soll. */
    static final int VERSION = 1;
    static final String EINSTELLUNG = "lieferant.ansprechpartner.mail-nachlauf.version";
    /** ID des zuletzt vollständig bearbeiteten Lieferanten. */
    static final String FORTSCHRITT = "lieferant.ansprechpartner.mail-nachlauf.fortschritt";
    /** {@code "lieferantId:mailId"} der zuletzt versuchten Mail im noch nicht fertigen Lieferanten. */
    static final String FORTSCHRITT_MAIL = "lieferant.ansprechpartner.mail-nachlauf.fortschritt-mail";
    /** Schlüssel im KI-Tageszähler (max. 40 Zeichen). */
    static final String ZAEHLER = "DOKUMENT_ANALYSE_NACHLAUF";
    /**
     * Höchstens so viele Mails mit offenem Anhang am Tag. Fest statt einstellbar: einmaliger Lauf; 200 Mails
     * entsprechen der Standard-Tagesgrenze der übrigen KI-Hintergrundfunktionen.
     */
    static final int MAILS_JE_TAG = 200;

    public enum Ergebnis { ERLEDIGT, SCHON_ERLEDIGT, TAGESGRENZE, FEHLER, LAEUFT_SCHON }

    private final LieferantEmailResolver resolver;
    private final LieferantAnsprechpartnerRepository ansprechpartnerRepository;
    private final LieferantenRepository lieferantenRepository;
    private final LieferantMailRueckwirkung rueckwirkung;
    private final SystemSettingsService einstellungen;
    private final KiTagesverbrauchRepository verbrauch;
    private final Clock uhr;
    private final AtomicBoolean laeuft = new AtomicBoolean();

    /** Läuft nur, solange er nicht erledigt ist; nie zweimal gleichzeitig. Fehler werden nur protokolliert. */
    public Ergebnis nachholenFallsNoetig() {
        if (zahl(einstellungen.get(EINSTELLUNG, "0")) >= VERSION) {
            return Ergebnis.SCHON_ERLEDIGT;
        }
        if (!laeuft.compareAndSet(false, true)) {
            return Ergebnis.LAEUFT_SCHON;
        }
        try {
            return durchlaufen();
        } catch (Exception e) {
            log.error("[AnsprechpartnerNachlauf] Abgebrochen, nächster Versuch beim nächsten Lauf: {}",
                    e.getClass().getSimpleName());
            return Ergebnis.FEHLER;
        } finally {
            laeuft.set(false);
        }
    }

    private Ergebnis durchlaufen() {
        resolver.refresh();
        long fertigBis = zahl(einstellungen.get(FORTSCHRITT, "0"));
        Map<Long, List<String>> offen = adressenJeLieferant().tailMap(fertigBis, false);
        log.info("[AnsprechpartnerNachlauf] Starte für {} Lieferanten (fertig bis ID {})", offen.size(), fertigBis);
        Budget budget = () -> verbrauch.reserviere(ZAEHLER, LocalDate.now(uhr), MAILS_JE_TAG);
        Lauf gesamt = Lauf.LEER;
        for (Map.Entry<Long, List<String>> eintrag : offen.entrySet()) {
            Long lieferantId = eintrag.getKey();
            Lieferanten lieferant = lieferantenRepository.findById(lieferantId).orElse(null);
            if (lieferant != null) {
                for (String adresse : eintrag.getValue()) {
                    gesamt = gesamt.plus(rueckwirkung.ordneAdresseZu(lieferant, adresse, false));
                }
                gesamt = gesamt.plus(rueckwirkung.liesOffeneAnhaengeEin(lieferantId, budget,
                        versuchtBis(lieferantId), mailId -> merkeMail(lieferantId, mailId)));
                if (gesamt.budgetErschoepft()) {
                    return tagesgrenze(gesamt);
                }
            }
            einstellungen.save(FORTSCHRITT, String.valueOf(lieferantId),
                    "Einmalige Mail-Zuordnung für Ansprechpartner: zuletzt fertiger Lieferant");
            einstellungen.save(FORTSCHRITT_MAIL, "", "Einmalige Mail-Zuordnung: zuletzt versuchte Mail");
        }
        einstellungen.save(EINSTELLUNG, String.valueOf(VERSION),
                "Einmalige Zuordnung älterer Mails bestehender Lieferanten-Ansprechpartner erledigt");
        log.info("[AnsprechpartnerNachlauf] Fertig: {} Mails zugeordnet, {} Dokumente nachgelesen, {} Anhang-Fehler",
                gesamt.zugeordnet(), gesamt.dokumente(), gesamt.anhangFehler());
        return Ergebnis.ERLEDIGT;
    }

    private Ergebnis tagesgrenze(Lauf bisher) {
        log.info("[AnsprechpartnerNachlauf] Tagesgrenze von {} Mails erreicht ({} zugeordnet) – weiter beim "
                + "nächsten Lauf", MAILS_JE_TAG, bisher.zugeordnet());
        return Ergebnis.TAGESGRENZE;
    }

    /** Zuletzt versuchte Mail dieses Lieferanten aus einem früheren, unterbrochenen Lauf; sonst 0. */
    private long versuchtBis(Long lieferantId) {
        String wert = einstellungen.get(FORTSCHRITT_MAIL, "");
        if (wert == null) {
            return 0L;
        }
        int trenner = wert.indexOf(':');
        if (trenner < 0 || zahl(wert.substring(0, trenner)) != lieferantId) {
            return 0L;
        }
        return zahl(wert.substring(trenner + 1));
    }

    private void merkeMail(Long lieferantId, long mailId) {
        einstellungen.save(FORTSCHRITT_MAIL, lieferantId + ":" + mailId,
                "Einmalige Mail-Zuordnung: zuletzt versuchte Mail");
    }

    /** Eine Abfrage für alle Adressen, nach Lieferant gruppiert und nach ID sortiert. */
    private TreeMap<Long, List<String>> adressenJeLieferant() {
        TreeMap<Long, List<String>> ergebnis = new TreeMap<>();
        for (LieferantAnsprechpartnerAdresse person : ansprechpartnerRepository.findeAlleAdressen()) {
            if (person.lieferantId() != null && person.email() != null && !person.email().isBlank()) {
                ergebnis.computeIfAbsent(person.lieferantId(), id -> new ArrayList<>()).add(person.email().trim());
            }
        }
        return ergebnis;
    }

    private static long zahl(String wert) {
        try {
            return wert == null || wert.isBlank() ? 0L : Long.parseLong(wert.trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
