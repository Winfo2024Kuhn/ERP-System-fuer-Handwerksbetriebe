package org.example.kalkulationsprogramm.service;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantDetailDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantStatistikDto;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * Ermittelt serverseitig, welche Lieferanten-Dokumenttypen der aufrufende
 * Benutzer sehen darf (Abteilungsrechte aus {@code abteilung_dokument_berechtigung}).
 *
 * <p>Der Aufrufer wird nie aus Client-Angaben wie einer Mitarbeiter-ID abgeleitet:
 * <ol>
 *   <li>Mobile-PWA: gültiges Mitarbeiter-Login-Token ({@code ?token=} oder vom
 *       Mobile-Filter geprüfter {@code X-Auth-Token} als {@code MobilePrincipal}).</li>
 *   <li>PC: Spring-Security-Principal der Session. {@code ROLE_ADMIN} sieht alle
 *       Typen; alle anderen die Typen ihres verknüpften Mitarbeiters.</li>
 * </ol>
 * Wer weder ein gültiges Token noch eine Session hat, ist nicht angemeldet.
 * Wer angemeldet, aber keinem Mitarbeiter zugeordnet ist (und kein Admin), sieht nichts.
 */
@Service
@RequiredArgsConstructor
public class LieferantDokumentZugriffService {

    private final BelegZugriff belegZugriff;
    private final LieferantDokumentService dokumentService;

    /**
     * @return die sichtbaren Dokumenttypen (ggf. leer), oder {@link Optional#empty()}
     *         wenn der Aufrufer nicht angemeldet ist (Controller antwortet dann mit 401).
     */
    public Optional<Set<LieferantDokumentTyp>> sichtbareTypen(String token, Authentication auth) {
        Mitarbeiter perToken = belegZugriff.mitarbeiterZumCode(token);
        if (perToken != null) {
            return Optional.of(typenVon(perToken));
        }
        if (auth != null && auth.getPrincipal() instanceof MobilePrincipal) {
            // Token im Header, vom Mobile-Filter geprüft: nie Admin-Rechte, nur die des Mitarbeiters.
            Mitarbeiter perMobile = belegZugriff.aufrufer(null, auth);
            return Optional.of(perMobile == null ? keine() : typenVon(perMobile));
        }
        if (auth == null || !(auth.getPrincipal() instanceof FrontendUserPrincipal principal)) {
            return Optional.empty();
        }
        if (principal.hasRole(FrontendUserRole.ADMIN)) {
            return Optional.of(EnumSet.allOf(LieferantDokumentTyp.class));
        }
        Mitarbeiter perSession = belegZugriff.aufrufer(null, auth);
        return Optional.of(perSession == null ? keine() : typenVon(perSession));
    }

    /**
     * Beschränkt eine Lieferanten-Detailantwort auf die sichtbaren Dokumenttypen: Dokumente und
     * Kennzahlen aus Dokumenten. E-Mail-Anhänge (Rechnung per Mail) prüft der E-Mail-Reiter selbst
     * über {@link #gesperrteAnhaenge}. Wer nicht zuzuordnen
     * ist, bekommt nichts davon — die Stammdaten bleiben unberührt.
     */
    public void beschraenkeDokumente(LieferantDetailDto detail, String token, Authentication auth) {
        Set<LieferantDokumentTyp> sichtbar = sichtbareTypen(token, auth).orElseGet(this::keine);
        beschraenkeStatistik(detail.getStatistik(), sichtbar);
        List<LieferantDokumentDto.Response> dokumente = detail.getDokumente();
        if (dokumente == null) {
            // nurStammdaten: nur der Zähler für den Reiter ist gefüllt, aber ungefiltert.
            if (!sichtbar.equals(EnumSet.allOf(LieferantDokumentTyp.class))) {
                detail.setDokumenteAnzahl(dokumentService.zaehleDokumente(detail.getId(), sichtbar));
            }
            return;
        }
        List<LieferantDokumentDto.Response> erlaubt = beschraenkeDokumente(dokumente, sichtbar);
        detail.setDokumente(erlaubt);
        detail.setDokumenteAnzahl((long) erlaubt.size());
    }

    /** Filtert auch Dokumentverknüpfungen, damit verbotene Typen keine Metadaten preisgeben. */
    public List<LieferantDokumentDto.Response> beschraenkeDokumente(
            List<LieferantDokumentDto.Response> dokumente, Set<LieferantDokumentTyp> sichtbar) {
        return dokumente.stream()
                .map(d -> beschraenkeDokument(d, sichtbar))
                .flatMap(Optional::stream)
                .toList();
    }

    /**
     * Einzelnes Dokument: leer, wenn der Typ nicht sichtbar ist (Controller antwortet dann 404,
     * damit die Existenz nicht verraten wird). Sonst mit gefilterten Verknüpfungen.
     */
    public Optional<LieferantDokumentDto.Response> beschraenkeDokument(
            LieferantDokumentDto.Response dokument, Set<LieferantDokumentTyp> sichtbar) {
        if (dokument == null || dokument.getTyp() == null || !sichtbar.contains(dokument.getTyp())) {
            return Optional.empty();
        }
        if (dokument.getVerknuepfteDokumente() != null) {
            dokument.setVerknuepfteDokumente(dokument.getVerknuepfteDokumente().stream()
                    .filter(ref -> ref.getTyp() != null && sichtbar.contains(ref.getTyp()))
                    .toList());
        }
        return Optional.of(dokument);
    }

    /**
     * Ist das Dokument mit dieser ID für den Aufrufer sichtbar? Unbekannte IDs gelten als
     * nicht sichtbar, damit schreibende Endpunkte nicht verraten, ob die ID existiert.
     */
    public boolean istSichtbar(Long dokumentId, Set<LieferantDokumentTyp> sichtbar) {
        if (dokumentId == null) {
            return false;
        }
        var dokument = dokumentService.findById(dokumentId);
        return dokument != null && sichtbar.contains(dokument.getTyp());
    }

    /**
     * Das Dokument, wenn der Aufrufer es öffnen darf: Der Typ ist sichtbar und es gehört zu genau
     * diesem Lieferanten. Ohne die Lieferanten-Prüfung ließe sich jedes Dokument über eine beliebige
     * Lieferanten-ID abrufen, denn die Dateisuche schaut auch in gemeinsame Ordner. Leer heißt für
     * den Controller 404 – so verrät die Antwort nicht, ob es die ID gibt.
     */
    public Optional<LieferantDokument> sichtbaresDokument(Long lieferantId, Long dokumentId,
            Set<LieferantDokumentTyp> sichtbar) {
        if (lieferantId == null || dokumentId == null) {
            return Optional.empty();
        }
        LieferantDokument dokument = dokumentService.findById(dokumentId);
        if (dokument == null || !sichtbar.contains(dokument.getTyp()) || dokument.getLieferant() == null
                || !lieferantId.equals(dokument.getLieferant().getId())) {
            return Optional.empty();
        }
        return Optional.of(dokument);
    }

    /**
     * Darf der Aufrufer diesen E-Mail-Anhang öffnen? Nein, wenn er als Lieferanten-Dokument
     * eines nicht sichtbaren Typs abgelegt ist (z. B. eine Rechnung, die per Mail kam).
     * Anhänge ohne Dokument sind frei.
     */
    public boolean istAnhangSichtbar(Long anhangId, Set<LieferantDokumentTyp> sichtbar) {
        return anhangId == null || gesperrteAnhaenge(Set.of(anhangId), sichtbar).isEmpty();
    }

    /**
     * Blendet Kennzahlen aus, die aus nicht sichtbaren Dokumenttypen stammen:
     * Gesamtkosten (Rechnungen) sowie Bestellungen und Lieferzeit (Auftragsbestätigungen).
     */
    public void beschraenkeStatistik(LieferantStatistikDto statistik, Set<LieferantDokumentTyp> sichtbar) {
        if (statistik == null) {
            return;
        }
        if (!sichtbar.contains(LieferantDokumentTyp.RECHNUNG)) {
            statistik.setGesamtKosten(null);
        }
        if (!sichtbar.contains(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG)) {
            statistik.setBestellungAnzahl(0);
            statistik.setLieferzeit(null);
        }
    }

    /**
     * Welche dieser E-Mail-Anhänge sind als Dokument eines nicht sichtbaren Typs abgelegt? Anhänge ohne
     * Dokument sind frei. Genutzt von {@link #istAnhangSichtbar} und dem E-Mail-Reiter (Lieferant).
     */
    public Set<Long> gesperrteAnhaenge(Collection<Long> anhangIds, Set<LieferantDokumentTyp> sichtbar) {
        Set<Long> ids = anhangIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        EnumSet<LieferantDokumentTyp> gesperrteTypen = EnumSet.allOf(LieferantDokumentTyp.class);
        gesperrteTypen.removeAll(sichtbar);
        if (ids.isEmpty() || gesperrteTypen.isEmpty()) {
            return Set.of();
        }
        return dokumentService.findAnhangIdsMitTyp(ids, gesperrteTypen);
    }

    private Set<LieferantDokumentTyp> typenVon(Mitarbeiter mitarbeiter) {
        var sichtbar = dokumentService.getBerechtigungen(mitarbeiter.getId()).getSichtbareTypen();
        return sichtbar.isEmpty() ? keine() : EnumSet.copyOf(sichtbar);
    }

    /** EnumSet statt Set.of(): {@code contains(null)} wirft dort keine NPE. */
    private Set<LieferantDokumentTyp> keine() {
        return EnumSet.noneOf(LieferantDokumentTyp.class);
    }
}
