package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.AbteilungDokumentBerechtigungRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Die eine Rechteprüfung für Belege, Kasse und Buchhaltung: Wer ruft auf, und darf er Belege sehen bzw. erfassen?
 *
 * <ul>
 * <li><b>Aufrufer</b> ({@link #aufrufer}): Handy über den geprüften Anmelde-Code, PC über die Sitzung und die feste
 * Verknüpfung Benutzer → Mitarbeiter. Bewusst nie über den Benutzernamen – den darf jeder selbst ändern und sich so
 * als Kollege ausgeben.</li>
 * <li><b>Rechte</b> ({@link #rechte}): Abteilungsrechte für den Dokumenttyp {@code BELEG} (Administration →
 * Lieferanten-Dokumentenrechte). „Sehen“ = lesen, „Scannen“ = erfassen, prüfen, ändern, verwerfen.</li>
 * <li><b>Handy</b> ({@link #pruefeHandyEigentum}): am Handy nur eigene Uploads; fremde und fehlende Belege sind
 * nicht unterscheidbar (404).</li>
 * </ul>
 * Fehlt ein Recht, antworten die Endpunkte mit 403 und {@link #KEIN_RECHT} bzw. {@link #KEIN_SCHREIBRECHT}.
 */
@Component
@RequiredArgsConstructor
public class BelegZugriff {

    /** Meldung bei fehlendem Leserecht (HTTP 403). */
    public static final String KEIN_RECHT = "Für Belege fehlt die Berechtigung.";
    /** Meldung bei fehlendem Recht zum Erfassen und Bearbeiten (HTTP 403). */
    public static final String KEIN_SCHREIBRECHT = "Zum Erfassen und Bearbeiten von Belegen fehlt die Berechtigung.";

    private static final String BELEG_TYP = LieferantDokumentTyp.BELEG.name();

    private final AnmeldeCodes anmeldeCodes;
    private final MitarbeiterRepository mitarbeiterRepository;
    private final FrontendUserProfileRepository frontendUserProfileRepository;
    private final AbteilungDokumentBerechtigungRepository berechtigungRepository;

    /**
     * Aufrufer in dieser Reihenfolge:
     * <ol>
     * <li>Anmelde-Code als Parameter (ältere Handy-Fassungen) → aktiver Mensch über {@link AnmeldeCodes}.</li>
     * <li>Handy-Anmeldung aus dem Token-Filter ({@link MobilePrincipal}) → aktiver Mitarbeiter.</li>
     * <li>PC-Sitzung ({@link FrontendUserPrincipal}) → verknüpfter Mitarbeiter, nur wenn aktiv und Mensch.</li>
     * </ol>
     *
     * <p>Ohne eigene Transaktion: Jede Abfrage liest für sich, und alles, was die Prüfung braucht (Profil → Mitarbeiter,
     * Abteilungen), lädt eager. Bis #483 stand hier {@code @Transactional(readOnly = true)}; bei den Aufrufen aus
     * {@link #mitLeserecht}/{@link #mitSchreibrecht} griff sie als Aufruf innerhalb der Klasse ohnehin nicht.</p>
     *
     * @return der Mitarbeiter oder {@code null}, wenn niemand sicher zugeordnet werden kann
     */
    public Mitarbeiter aufrufer(String token, Authentication auth) {
        Mitarbeiter byToken = mitarbeiterZumCode(token);
        if (byToken != null) return byToken;
        if (auth != null && auth.getPrincipal() instanceof MobilePrincipal mobile) {
            return mitarbeiterRepository.findById(mobile.mitarbeiterId())
                    .filter(m -> Boolean.TRUE.equals(m.getAktiv()))
                    .orElse(null);
        }
        if (auth == null || !(auth.getPrincipal() instanceof FrontendUserPrincipal principal)) {
            return null;
        }
        if (principal.getId() != null) {
            Mitarbeiter linked = frontendUserProfileRepository.findById(principal.getId())
                    .map(p -> p.getMitarbeiter())
                    .orElse(null);
            if (linked != null && linked.getArt() == MitarbeiterArt.MENSCH && Boolean.TRUE.equals(linked.getAktiv())) {
                return linked;
            }
        }
        return null;
    }

    /**
     * Mitarbeiter zum Anmelde-Code – nur aktive Menschen: Deaktivierte verlieren mit altem Code sofort den
     * Zugriff (wie bei der Zeiterfassung).
     */
    public Mitarbeiter mitarbeiterZumCode(String token) {
        if (token == null || token.isBlank()) return null;
        return anmeldeCodes.findeAktiven(token).orElse(null);
    }

    /** Rechte des Mitarbeiters für Belege; ohne Mitarbeiter oder Abteilung keine. */
    public BelegDto.PermissionResponse rechte(Mitarbeiter mitarbeiter) {
        if (mitarbeiter == null || mitarbeiter.getAbteilungen() == null
                || mitarbeiter.getAbteilungen().isEmpty()) {
            return BelegDto.PermissionResponse.builder()
                    .darfScannen(false).darfSehen(false).build();
        }
        List<Long> abteilungIds = mitarbeiter.getAbteilungen().stream().map(Abteilung::getId).toList();
        Set<String> sichtbar = Set.copyOf(berechtigungRepository.findSichtbareTypenByAbteilungIds(abteilungIds));
        Set<String> scanbar = Set.copyOf(berechtigungRepository.findScanbarTypenByAbteilungIds(abteilungIds));
        return BelegDto.PermissionResponse.builder()
                .darfSehen(sichtbar.contains(BELEG_TYP))
                .darfScannen(scanbar.contains(BELEG_TYP))
                .build();
    }

    /** Leserecht; ohne Aufrufer nie. */
    public boolean darfSehen(Mitarbeiter aufrufer) {
        return aufrufer != null && rechte(aufrufer).isDarfSehen();
    }

    /** Recht zum Erfassen, Prüfen, Ändern und Verwerfen; ohne Aufrufer nie. */
    public boolean darfScannen(Mitarbeiter aufrufer) {
        return aufrufer != null && rechte(aufrufer).isDarfScannen();
    }

    /**
     * Aufrufer mit Leserecht für Belege.
     *
     * @throws ResponseStatusException 403 mit {@link #KEIN_RECHT}, wenn niemand angemeldet ist oder das Recht fehlt
     */
    public Mitarbeiter mitLeserecht(String token, Authentication auth) {
        Mitarbeiter aufrufer = aufrufer(token, auth);
        if (!darfSehen(aufrufer)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, KEIN_RECHT);
        }
        return aufrufer;
    }

    /**
     * Aufrufer mit dem Recht, Belege zu erfassen und zu bearbeiten.
     *
     * @throws ResponseStatusException 403 mit {@link #KEIN_SCHREIBRECHT}, wenn niemand angemeldet ist oder das Recht fehlt
     */
    public Mitarbeiter mitSchreibrecht(String token, Authentication auth) {
        Mitarbeiter aufrufer = aufrufer(token, auth);
        if (!darfScannen(aufrufer)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, KEIN_SCHREIBRECHT);
        }
        return aufrufer;
    }

    /**
     * Am Handy zeigt die App wie die Scan-Liste ausschließlich eigene Uploads; am PC zählen nur die Abteilungsrechte.
     *
     * @throws ResponseStatusException 404 „Beleg nicht gefunden“ am Handy für fremde, nicht zugeordnete und fehlende
     *                                 Belege (nicht unterscheidbar)
     */
    public void pruefeHandyEigentum(Beleg beleg) {
        MobilePrincipal mobile = MobilePrincipal.current();
        if (mobile != null && (beleg == null || beleg.getUploadedBy() == null
                || !Objects.equals(mobile.mitarbeiterId(), beleg.getUploadedBy().getId()))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Beleg nicht gefunden");
        }
    }
}
