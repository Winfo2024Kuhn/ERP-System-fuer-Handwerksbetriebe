package org.example.kalkulationsprogramm.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.DokumentFreigabe;
import org.example.kalkulationsprogramm.domain.FreigabeStatus;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageListenFilter;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageResponseDto;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageSeiteResponseDto;
import org.example.kalkulationsprogramm.mapper.AnfrageDtoMapper;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * Suche und Seitenliste der Anfragen ({@code GET /api/anfragen}, mit und ohne {@code page}) sowie die
 * Jahre für den Jahresfilter. Beide Listen nutzen dieselbe Trefferauswahl ({@link #findeGefiltert}).
 *
 * <p>Die Seitenliste lädt noch alle Treffer und schneidet erst im Speicher (Altformat
 * {@link AnfrageSeiteResponseDto}); gemappt wird nur die angeforderte Seite. Die Umstellung auf eine
 * Seitenabfrage in der Datenbank ({@code SeitenAnfrage}/{@code Seite<T>}) ist ein eigenes Thema.
 */
@Service
@RequiredArgsConstructor
public class AnfrageSuche {

    private final AnfrageRepository anfrageRepository;
    private final DokumentFreigabeService dokumentFreigabeService;
    private final AnfrageDtoMapper anfrageDtoMapper;

    /**
     * Ungeseitete Trefferliste: Freitext {@code q} (Bauvorhaben, Kunde, E-Mail) geht vor den
     * Einzelfeldern; {@code jahr} grenzt nach Anlegedatum ein; {@code nurOhneProjekt} blendet
     * Anfragen aus, die schon an einem Projekt hängen.
     */
    public List<AnfrageResponseDto> suche(Integer jahr,
            String kundenname,
            String bauvorhaben,
            String anfragesnummer,
            String q,
            boolean nurOhneProjekt) {
        return findeGefiltert(jahr, kundenname, bauvorhaben, anfragesnummer, q, nurOhneProjekt).stream()
                .map(anfrageDtoMapper::zuDto)
                .collect(Collectors.toList());
    }

    /**
     * Seitenliste der Anfragen-Übersicht mit allen Filtern (Angebots-Status,
     * offen/beendet, Webseite/manuell) und Sortierung nach Anlegezeitpunkt.
     * Gefiltert und sortiert wird <b>vor</b> der Paginierung, damit jede Seite
     * zur gesamten Trefferliste passt. Gemappt wird nur der Seitenausschnitt – das spart
     * die Folgeabfragen im Mapping für alle übrigen Treffer.
     */
    public AnfrageSeiteResponseDto sucheSeiteGefiltert(Integer jahr,
            String kundenname,
            String bauvorhaben,
            String anfragesnummer,
            String q,
            boolean nurOhneProjekt,
            AnfrageListenFilter filter,
            int page,
            int size) {
        int seite = Math.max(0, page);
        int seitenGroesse = Math.min(Math.max(1, size), 100);
        AnfrageListenFilter f = filter != null ? filter : AnfrageListenFilter.nurFreigabe(null);

        // Mutable Kopie, weil sowohl Repository-Returns (z.B. {@code List.of(...)} in Tests)
        // als auch nachgelagerte Filter-Streams unveränderliche Listen liefern können.
        List<Anfrage> alle = new ArrayList<>(
                findeGefiltert(jahr, kundenname, bauvorhaben, anfragesnummer, q, nurOhneProjekt));
        alle = filtereNachFreigabeStatus(alle, f.freigabe());
        alle = filtereNachStatus(alle, f.status());

        Set<Long> webseitenIds = ladeWebseitenAnfrageIds(alle);
        alle = filtereNachHerkunft(alle, f.herkunft(), webseitenIds);

        // createdAt wird per @PrePersist immer gesetzt; LocalDateTime.MIN ist nur ein
        // Fallback für Altbestände ohne Wert, damit solche Datensätze ans Ende rutschen.
        Comparator<Anfrage> nachAnlage = Comparator.comparing(
                (Anfrage a) -> a.getCreatedAt() != null ? a.getCreatedAt() : LocalDateTime.MIN);
        boolean aeltesteZuerst = "alt".equalsIgnoreCase(trimToNull(f.sortierung()));
        alle.sort(aeltesteZuerst ? nachAnlage : nachAnlage.reversed());

        int gesamt = alle.size();
        int von = Math.min(seite * seitenGroesse, gesamt);
        int bis = Math.min(von + seitenGroesse, gesamt);
        List<AnfrageResponseDto> mapped = alle.subList(von, bis).stream()
                .map(a -> {
                    AnfrageResponseDto dto = anfrageDtoMapper.zuDto(a);
                    dto.setAusWebseite(a.getId() != null && webseitenIds.contains(a.getId()));
                    return dto;
                })
                .collect(Collectors.toList());

        return new AnfrageSeiteResponseDto(mapped, gesamt, seite, seitenGroesse);
    }

    public List<Integer> verfuegbareAnlegeJahre() {
        List<Integer> jahre = anfrageRepository.findDistinctAnlegedatumJahre();
        return jahre != null ? jahre : List.of();
    }

    /**
     * Gemeinsame Trefferauswahl für {@link #suche} und {@link #sucheSeiteGefiltert}: liefert die
     * passenden {@link Anfrage}-Entities ohne Mapping und ohne Paginierung.
     */
    private List<Anfrage> findeGefiltert(Integer jahr,
            String kundenname,
            String bauvorhaben,
            String anfragesnummer,
            String q,
            boolean nurOhneProjekt) {
        String freitext = trimToNull(q);
        LocalDate startDate = jahr != null ? LocalDate.of(jahr, 1, 1) : null;
        LocalDate endDate = jahr != null ? LocalDate.of(jahr, 12, 31) : null;

        if (freitext != null) {
            return anfrageRepository.searchByBauvorhabenOrKundeOrEmail(freitext).stream()
                    .filter(a -> !nurOhneProjekt || a.getProjekt() == null)
                    .filter(a -> startDate == null || imZeitraum(a.getAnlegedatum(), startDate, endDate))
                    .collect(Collectors.toList());
        }

        String kn = trimToNull(kundenname);
        String bv = trimToNull(bauvorhaben);
        String anr = trimToNull(anfragesnummer);
        boolean noFilters = (jahr == null) && kn == null && bv == null && anr == null;

        List<Anfrage> alle = noFilters
                ? anfrageRepository.findAllWithKundenEmails()
                : anfrageRepository.search(kn, bv, startDate, endDate, anr);

        if (nurOhneProjekt) {
            alle = alle.stream().filter(a -> a.getProjekt() == null).collect(Collectors.toList());
        }
        return alle;
    }

    private static boolean imZeitraum(LocalDate datum, LocalDate von, LocalDate bis) {
        return datum != null && !datum.isBefore(von) && !datum.isAfter(bis);
    }

    /** {@code offen} = noch nicht beendet, {@code beendet} = als beendet markiert. */
    private List<Anfrage> filtereNachStatus(List<Anfrage> anfragen, String status) {
        String wunsch = trimToNull(status);
        if (wunsch == null) {
            return anfragen;
        }
        return switch (wunsch.toLowerCase(Locale.ROOT)) {
            case "offen" -> anfragen.stream().filter(a -> !a.isAbgeschlossen()).collect(Collectors.toList());
            case "beendet" -> anfragen.stream().filter(Anfrage::isAbgeschlossen).collect(Collectors.toList());
            default -> anfragen;
        };
    }

    private Set<Long> ladeWebseitenAnfrageIds(Collection<Anfrage> anfragen) {
        if (anfragen.isEmpty()) {
            return Set.of();
        }
        List<Long> ids = anfrageRepository.findFunnelAnfrageIds(AnfrageFunnelService.SYSTEM_MITARBEITER_KENNUNG);
        return ids != null ? new HashSet<>(ids) : Set.of();
    }

    private List<Anfrage> filtereNachHerkunft(List<Anfrage> anfragen, String herkunft, Set<Long> webseitenIds) {
        String wunsch = trimToNull(herkunft);
        if (wunsch == null) {
            return anfragen;
        }
        return switch (wunsch.toLowerCase(Locale.ROOT)) {
            case "webseite" -> anfragen.stream()
                    .filter(a -> a.getId() != null && webseitenIds.contains(a.getId()))
                    .collect(Collectors.toList());
            case "manuell" -> anfragen.stream()
                    .filter(a -> a.getId() == null || !webseitenIds.contains(a.getId()))
                    .collect(Collectors.toList());
            default -> anfragen;
        };
    }

    /**
     * Reduziert die Trefferliste auf Anfragen, deren jüngste digitale Freigabe zum
     * gewünschten Status passt. {@code null}, leer oder {@code "all"} lässt die Liste
     * unverändert.
     * <p>
     * Mapping der Frontend-Werte: {@code accepted} → ACCEPTED, {@code pending} → PENDING,
     * {@code expired} → EXPIRED oder REVOKED (aus Sicht des Handwerkers beides
     * „Link nicht mehr gültig").
     */
    private List<Anfrage> filtereNachFreigabeStatus(List<Anfrage> anfragen, String freigabe) {
        String wunsch = trimToNull(freigabe);
        if (wunsch == null || "all".equalsIgnoreCase(wunsch) || anfragen.isEmpty()) {
            return anfragen;
        }

        // Locale.ROOT: Auf einer türkischen JVM würde "PENDING".toLowerCase() zu
        // "pendıng" und der Filter fiele stillschweigend auf „alles anzeigen" zurück.
        Set<FreigabeStatus> erlaubteStatus = switch (wunsch.toLowerCase(Locale.ROOT)) {
            case "accepted" -> Set.of(FreigabeStatus.ACCEPTED);
            case "pending" -> Set.of(FreigabeStatus.PENDING);
            case "expired" -> Set.of(FreigabeStatus.EXPIRED, FreigabeStatus.REVOKED);
            default -> Set.of();
        };
        if (erlaubteStatus.isEmpty()) {
            // Unbekannter Filterwert: lieber alles zeigen als grundlos eine leere Seite.
            return anfragen;
        }

        List<Long> ids = anfragen.stream()
                .map(Anfrage::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        Map<Long, DokumentFreigabe> freigabenProAnfrage = dokumentFreigabeService.findJuengsteProAnfrage(ids);

        return anfragen.stream()
                .filter(a -> {
                    DokumentFreigabe f = a.getId() != null ? freigabenProAnfrage.get(a.getId()) : null;
                    return f != null && erlaubteStatus.contains(f.getStatus());
                })
                .collect(Collectors.toList());
    }

    private static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
