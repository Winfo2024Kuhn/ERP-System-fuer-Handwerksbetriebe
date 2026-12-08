package org.example.kalkulationsprogramm.service.zeiterfassung;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.Arbeitsgang;
import org.example.kalkulationsprogramm.domain.DokumentGruppe;
import org.example.kalkulationsprogramm.domain.Produktkategorie;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektDokument;
import org.example.kalkulationsprogramm.domain.ProjektProduktkategorie;
import org.example.kalkulationsprogramm.dto.Arbeitsgang.ArbeitsgangResponseDto;
import org.example.kalkulationsprogramm.mapper.ArbeitsgangMapper;
import org.example.kalkulationsprogramm.repository.ArbeitsgangRepository;
import org.example.kalkulationsprogramm.repository.ProduktkategorieRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Stammdaten, aus denen der Mitarbeiter in der Handy-App auswählt: offene Projekte (auch für die Arbeit ohne
 * Netz), ein einzelnes Projekt für Links, Produktkategorien mit vollem Pfad, die Arbeitsgänge seiner Abteilungen,
 * die Bilder eines Projekts und die Feiertage eines Jahres.
 */
@Service
@RequiredArgsConstructor
public class ZeiterfassungAuswahlService {

    private final ProjektRepository projektRepository;
    private final ProduktkategorieRepository produktkategorieRepository;
    private final AnmeldeCodes anmeldeCodes;
    private final ArbeitsgangRepository arbeitsgangRepository;
    private final ArbeitsgangMapper arbeitsgangMapper;
    private final DateiSpeicherService dateiSpeicherService;
    private final FeiertagService feiertagService;

    /**
     * Nur nicht beendete Projekte. Ohne Suche lädt das Handy alle offenen Projekte (Arbeit ohne Netz) – darum
     * gefiltert in der Datenbank und mit Kunde in einer Abfrage statt einer je Projekt.
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getOpenProjekte(Integer limit, String search) {
        List<Projekt> projekte = search != null && !search.isBlank()
                ? projektRepository.searchByBauvorhabenOrKundeOrEmail(search)
                : projektRepository.findOffeneMitKunde();
        return projekte.stream()
                .filter(p -> !p.isAbgeschlossen())
                .limit(limit != null && limit > 0 ? limit : Long.MAX_VALUE)
                .map(ZeiterfassungAuswahlService::projektAlsMap)
                .collect(Collectors.toList());
    }

    /**
     * Ein Projekt im selben Format wie {@link #getOpenProjekte}, auch wenn es abgeschlossen ist – für Links aus
     * der App (z. B. verknüpfter Auftrag im Kalender), wenn das Projekt nicht in der Liste der offenen steht.
     */
    public Optional<Map<String, Object>> getProjektById(Long projektId) {
        return projektRepository.findById(projektId).map(ZeiterfassungAuswahlService::projektAlsMap);
    }

    /** Alle Produktkategorien mit vollem Pfad. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getKategorienMitPfad() {
        return produktkategorieRepository.findAll().stream()
                .map(ZeiterfassungAuswahlService::kategorieAlsMap)
                .collect(Collectors.toList());
    }

    /** Nur die dem Projekt zugeordneten Produktkategorien; unbekanntes Projekt = leere Liste. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getKategorienByProjektId(Long projektId) {
        Projekt projekt = projektRepository.findById(projektId).orElse(null);
        if (projekt == null) {
            return Collections.emptyList();
        }
        return projekt.getProjektProduktkategorien().stream()
                .map(ProjektProduktkategorie::getProduktkategorie)
                .filter(Objects::nonNull)
                .map(ZeiterfassungAuswahlService::kategorieAlsMap)
                .collect(Collectors.toList());
    }

    /**
     * Arbeitsgänge der Abteilungen des Mitarbeiters (er kann mehreren angehören), alphabetisch. Ohne Abteilung
     * alle Arbeitsgänge. Unbekannter oder inaktiver Code: leer (Controller: 404).
     */
    @Transactional(readOnly = true)
    public Optional<List<ArbeitsgangResponseDto>> getArbeitsgaengeByMitarbeiterToken(String token) {
        return anmeldeCodes.findeAktiven(token).map(mitarbeiter -> {
            boolean ohneAbteilung = mitarbeiter.getAbteilungen() == null || mitarbeiter.getAbteilungen().isEmpty();
            Set<Long> abteilungIds = ohneAbteilung ? Set.of() : mitarbeiter.getAbteilungen().stream()
                    .map(Abteilung::getId)
                    .collect(Collectors.toSet());
            return arbeitsgangRepository.findAll().stream()
                    .filter(ag -> ohneAbteilung
                            || (ag.getAbteilung() != null && abteilungIds.contains(ag.getAbteilung().getId())))
                    .sorted(Comparator.comparing(Arbeitsgang::getBeschreibung, String.CASE_INSENSITIVE_ORDER))
                    .map(arbeitsgangMapper::toArbeitsgangResponseDto)
                    .collect(Collectors.toList());
        });
    }

    /** Alle Bilder (Gruppe {@code BILDER}) eines Projekts mit Adresse und Vorschau-Adresse. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getProjektBilder(Long projektId) {
        List<ProjektDokument> alleDokumente = dateiSpeicherService.holeDokumenteZuProjekt(projektId);
        return alleDokumente.stream()
                .filter(dok -> dok.getDokumentGruppe() == DokumentGruppe.BILDER)
                .map(ZeiterfassungAuswahlService::bildAlsMap)
                .collect(Collectors.toList());
    }

    /** Aktive Feiertage eines Jahres im eingestellten Bundesland. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getFeiertage(int jahr) {
        return feiertagService.getFeiertageForJahr(jahr).stream()
                .map(f -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("datum", f.getDatum().toString());
                    map.put("bezeichnung", f.getBezeichnung());
                    map.put("halbTag", f.isHalbTag());
                    map.put("bundesland", f.getBundesland());
                    return map;
                })
                .collect(Collectors.toList());
    }

    /** Voller Pfad einer Kategorie, z. B. „Dach / Dachdeckung / Flachdach“. */
    static String kategoriePfad(Produktkategorie k) {
        List<String> pathParts = new ArrayList<>();
        Produktkategorie current = k;
        while (current != null) {
            pathParts.add(0, current.getBezeichnung());
            current = current.getUebergeordneteKategorie();
        }
        return String.join(" / ", pathParts);
    }

    private static Map<String, Object> kategorieAlsMap(Produktkategorie k) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", k.getId());
        map.put("name", kategoriePfad(k));
        map.put("bezeichnung", k.getBezeichnung());
        return map;
    }

    private static Map<String, Object> bildAlsMap(ProjektDokument dok) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", dok.getId());
        map.put("name", dok.getOriginalDateiname());
        // Ausgeliefert über /api/dokumente/{gespeicherterDateiname}
        map.put("url", "/api/dokumente/" + dok.getGespeicherterDateiname());
        map.put("thumbnailUrl", "/api/dokumente/" + dok.getGespeicherterDateiname() + "/thumbnail");
        map.put("uploadDatum", dok.getUploadDatum());
        if (dok.getUploadedBy() != null) {
            map.put("uploadedByVorname", dok.getUploadedBy().getVorname());
            map.put("uploadedByNachname", dok.getUploadedBy().getNachname());
        }
        return map;
    }

    private static Map<String, Object> projektAlsMap(Projekt p) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", p.getId());
        map.put("name", p.getBauvorhaben());
        map.put("projektNummer", p.getAuftragsnummer());
        map.put("kundenName", p.getKunde());
        // Projektart (PAUSCHAL, REGIE, INTERN, GARANTIE)
        map.put("projektArt", p.getProjektArt().name());
        map.put("projektArtDisplayName", p.getProjektArt().getDisplayName());
        // Projekt-Status für die Anzeige in drei Stufen (offen, bezahlt, beendet)
        map.put("bezahlt", p.isBezahlt());
        map.put("abgeschlossen", p.isAbgeschlossen());
        // Adresse des Bauvorhabens
        map.put("projektStrasse", p.getStrasse());
        map.put("projektPlz", p.getPlz());
        map.put("projektOrt", p.getOrt());
        if (p.getKundenId() != null) {
            map.put("kundenStrasse", p.getKundenId().getStrasse());
            map.put("kundenPlz", p.getKundenId().getPlz());
            map.put("kundenOrt", p.getKundenId().getOrt());
            map.put("kundenTelefon", p.getKundenId().getTelefon());
            map.put("kundenMobil", p.getKundenId().getMobiltelefon());
            map.put("ansprechpartner", p.getKundenId().getAnsprechspartner());
            map.put("kundennummer", p.getKundenId().getKundennummer());
        } else {
            // Ohne Kunde: Projektadresse auch als Kundenadresse (für ältere App-Fassungen)
            map.put("kundenStrasse", p.getStrasse());
            map.put("kundenPlz", p.getPlz());
            map.put("kundenOrt", p.getOrt());
        }
        return map;
    }
}
