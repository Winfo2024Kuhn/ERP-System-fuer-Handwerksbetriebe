package org.example.kalkulationsprogramm.controller;

import java.util.List;

import org.example.kalkulationsprogramm.service.EmailAbsenderService;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/** Auskunft über die Absender-Adressen für das E-Mail-Formular. Verschickt wird über {@link UnifiedEmailController}. */
@RestController
@RequestMapping("/api/email")
@RequiredArgsConstructor
public class EmailController {
    private final EmailAbsenderService emailAbsenderService;
    private final SystemSettingsService systemSettingsService;

    /**
     * Liefert die im FirmaEditor konfigurierten, aktiven Absender-Adressen.
     * Wird {@code frontendUserId} mitgegeben, steht die dem Benutzer zuge-
     * wiesene Adresse als ERSTER Eintrag in der Liste - das Frontend kann
     * dann direkt {@code addresses[0]} als Default uebernehmen.
     */
    @GetMapping("/from-addresses")
    public ResponseEntity<List<String>> getFromAddresses(
            @RequestParam(value = "frontendUserId", required = false) Long frontendUserId) {
        return ResponseEntity.ok(emailAbsenderService.getPrioritizedFromAddresses(frontendUserId));
    }

    /**
     * Auskunft fuer den Verfassen-Dialog: Laeuft der Versand von
     * Ausgangsgeschaeftsdokumenten ueber ein eigenes Postfach, und unter welcher
     * Adresse?
     *
     * <p>Ist das der Fall, darf der Benutzer den Absender fuer Rechnungen,
     * Angebote und Auftragsbestaetigungen nicht mehr frei waehlen — eine Adresse
     * aus der allgemeinen Absender-Liste wuerde nicht zum versendenden Postfach
     * passen und beim Empfaenger an SPF und DKIM scheitern. Das Frontend sperrt
     * das Feld deshalb und zeigt die tatsaechliche Adresse an.</p>
     *
     * <p>Bewusst ohne Zugangsdaten: Dieser Endpoint ist — anders als
     * {@code /api/settings/**} — nicht auf Administratoren beschraenkt, weil
     * jeder Sachbearbeiter Dokumente verschickt. Er liefert daher nur den
     * Schalter und die nach aussen ohnehin sichtbare Absender-Adresse.</p>
     */
    @GetMapping("/dokument-absender")
    public ResponseEntity<DokumentAbsenderResponse> getDokumentAbsender() {
        boolean aktiv = systemSettingsService.nutztDokumentMailKonto();
        return ResponseEntity.ok(new DokumentAbsenderResponse(
                aktiv,
                aktiv ? systemSettingsService.getDokumentMailKonto().fromAddress() : null));
    }

    /**
     * @param aktiv   laeuft der Dokumentversand ueber ein eigenes Postfach?
     * @param address dessen Absender-Adresse; {@code null}, wenn nicht aktiv
     */
    public record DokumentAbsenderResponse(boolean aktiv, String address) {}
}
