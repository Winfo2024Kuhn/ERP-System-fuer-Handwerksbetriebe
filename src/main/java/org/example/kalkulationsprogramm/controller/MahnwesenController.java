package org.example.kalkulationsprogramm.controller;

import java.util.Map;

import org.example.kalkulationsprogramm.dto.mahnwesen.MahnungDruckDto;
import org.example.kalkulationsprogramm.service.AutoMahnVersandService;
import org.example.kalkulationsprogramm.service.AutoMahnVersandService.MahnlaufErgebnis;
import org.example.kalkulationsprogramm.service.mahnwesen.MahnungDruckService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Mahnwesen: Mahn-Lauf von Hand starten und Mahnungen ohne E-Mail-Adresse drucken.
 *
 * <p>Der Lauf geht taeglich per Cron ({@link AutoMahnVersandService}); {@code /lauf} stoesst
 * denselben Lauf sofort an. Nur fuer Admins (SecurityConfig), weil er echte E-Mails an Kunden
 * verschickt. Drucken darf jeder im Buero, der Finanzen sehen darf
 * ({@code FinanzenZugriffInterceptor}) — wie beim Bezahlt-Haken.</p>
 */
@RestController
@RequestMapping("/api/mahnwesen")
@RequiredArgsConstructor
public class MahnwesenController
{
    private final AutoMahnVersandService autoMahnVersandService;
    private final MahnungDruckService druckService;

    /**
     * Startet den Mahn-Lauf sofort und meldet zurueck, wie viele
     * Zahlungserinnerungen/Mahnungen verschickt wurden. Laeuft gerade schon
     * ein Lauf (Cron oder Doppel-Klick), antwortet der Endpoint mit 409 —
     * es wird kein zweiter Lauf gestartet (Schutz vor Doppel-Mahnungen).
     */
    @PostMapping("/lauf")
    public ResponseEntity<Map<String, Object>> starteMahnlauf()
    {
        MahnlaufErgebnis ergebnis = autoMahnVersandService.fuehreMahnlaufAus();

        return switch (ergebnis.status())
        {
            case LAEUFT_BEREITS -> ResponseEntity.status(HttpStatus.CONFLICT).body(antwort(
                    false, ergebnis,
                    "Der Mahn-Lauf läuft gerade schon. Bitte einen Moment warten "
                            + "und dann erneut versuchen."));
            case VERFAHREN_INAKTIV -> ResponseEntity.ok(antwort(
                    true, ergebnis,
                    "Das automatische Mahnverfahren ist ausgeschaltet. "
                            + "Schalte es unter Einstellungen → Nummern & Belege → Mahnungen ein."));
            case AUSGEFUEHRT -> ResponseEntity.ok(antwort(
                    ergebnis.fehlgeschlagen() == 0, ergebnis, ausgefuehrtMessage(ergebnis)));
        };
    }

    /**
     * Baut einen noch nicht gedruckten Brief neu (heutiges Datum, Frist, Anschrift, offener Betrag) und liefert
     * die Adresse der PDF. Setzt kein Druckdatum.
     */
    @PostMapping("/mahnungen/{id}/druck-vorbereiten")
    public MahnungDruckDto druckVorbereiten(@PathVariable Long id)
    {
        return druckService.druckVorbereiten(id);
    }

    /** Merkt sich heute als Druckdatum; ein zweiter Aufruf aendert nichts. */
    @PostMapping("/mahnungen/{id}/gedruckt")
    public MahnungDruckDto gedruckt(@PathVariable Long id)
    {
        return druckService.alsGedrucktMerken(id);
    }

    /**
     * Unterscheidet bewusst "nichts war faellig" von "es gab Fehler" — sonst
     * wuerde ein Lauf, bei dem jede faellige Rechnung mit einer Exception
     * abbricht, dem Admin faelschlich Entwarnung melden.
     */
    private static String ausgefuehrtMessage(MahnlaufErgebnis ergebnis)
    {
        StringBuilder sb = new StringBuilder();
        if (ergebnis.versendet() == 0 && ergebnis.zumDrucken() == 0 && ergebnis.fehlgeschlagen() == 0)
        {
            return "Lauf abgeschlossen — aktuell war keine Rechnung für eine "
                    + "Zahlungserinnerung oder Mahnung fällig.";
        }
        if (ergebnis.versendet() > 0)
        {
            sb.append(ergebnis.versendet())
              .append(" Zahlungserinnerung(en)/Mahnung(en) wurden per E-Mail an die Kunden verschickt.");
        }
        if (ergebnis.zumDrucken() > 0)
        {
            if (sb.length() > 0) sb.append(" ");
            sb.append(ergebnis.zumDrucken())
              .append(" Mahnung(en) liegen unter Offene Posten zum Drucken bereit, ")
              .append("weil keine E-Mail-Adresse hinterlegt ist.");
        }
        if (ergebnis.fehlgeschlagen() > 0)
        {
            if (sb.length() > 0) sb.append(" ");
            sb.append("Achtung: Bei ")
              .append(ergebnis.fehlgeschlagen())
              .append(" Rechnung(en) hat es nicht geklappt — Details stehen im Server-Protokoll.");
        }
        return sb.toString();
    }

    private static Map<String, Object> antwort(boolean success, MahnlaufErgebnis ergebnis, String message)
    {
        return Map.of(
                "success", success,
                "status", ergebnis.status().name(),
                "versendet", ergebnis.versendet(),
                "zumDrucken", ergebnis.zumDrucken(),
                "fehlgeschlagen", ergebnis.fehlgeschlagen(),
                "message", message);
    }
}
