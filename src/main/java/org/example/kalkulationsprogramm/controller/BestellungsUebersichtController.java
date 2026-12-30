package org.example.kalkulationsprogramm.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.example.kalkulationsprogramm.util.ProjektKennzeichen;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.*;
import org.example.kalkulationsprogramm.dto.Bestellung.BestellungsUebersichtDto;
import org.example.kalkulationsprogramm.dto.Bestellung.GeschaeftsdatenDto;
import org.example.kalkulationsprogramm.dto.Bestellung.KettenVorschlagDto;
import org.example.kalkulationsprogramm.dto.Bestellung.ProjektAnteil;
import org.example.kalkulationsprogramm.dto.Bestellung.ZuordnungDto;
import org.example.kalkulationsprogramm.repository.*;
import org.example.kalkulationsprogramm.service.BelegAbgelehntException;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.example.kalkulationsprogramm.service.beleg.KostenstellenVorschlag;
import org.example.kalkulationsprogramm.service.BestellungsUebersichtService;
import org.example.kalkulationsprogramm.service.KettenVorschlagService;
import org.example.kalkulationsprogramm.service.LieferantDokumentService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService;
import org.example.kalkulationsprogramm.service.RechnungsVorschlagService;
import org.example.kalkulationsprogramm.service.bestelluebersicht.BestellungsKettenSuche;
import org.example.kalkulationsprogramm.service.bestelluebersicht.KettenBau;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;

/**
 * REST-Endpoints der Bestellungs-Übersicht: Dokumenten-Ketten, Rechnungs-Vorschläge,
 * Ablegen/Zurückholen und Kosten-Zuordnung. Fertige und abgelegte Ketten liefert der
 * {@link VergangeneBestellungenController}. Belege ohne Lieferanten-Dokument behandelt der
 * {@link BelegkostenController}. Wie die Ketten gebildet, eingeordnet und
 * mit Rechnungen abgeglichen werden, steht im {@link BestellungsUebersichtService}.
 */
@RestController
@RequestMapping("/api/bestellungen-uebersicht")
@RequiredArgsConstructor
public class BestellungsUebersichtController {

    private final LieferantDokumentRepository dokumentRepository;
    private final LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    private final LieferantDokumentProjektAnteilRepository projektAnteilRepository;
    private final KostenstelleRepository kostenstelleRepository;
    private final FrontendUserProfileRepository frontendUserProfileRepository;
    private final BelegZugriff belegZugriff;
    private final RechnungsVorschlagService rechnungsVorschlagService;
    private final KettenVorschlagService kettenVorschlagService;
    private final LieferantDokumentService lieferantDokumentService;
    private final BestellungsUebersichtService bestellungsUebersichtService;
    private final LieferantDokumentZuordnungService zuordnungService;
    private final LieferantDokumentZugriffService zugriffService;
    private final KostenstellenVorschlag kostenstellenVorschlag;

    /** Höchstzahl Dokumente einer Kette für die Vorschlagssuche. */
    private static final int MAX_KETTEN_DOKUMENTE = 50;

    /** Standard und Obergrenze für „Ketten je Gruppe“ (Seite „Bestellungen“: „Mehr laden“). */
    static final int ANZAHL_STANDARD = 25;
    public static final int ANZAHL_MAX = 1000;

    /**
     * Dokumenten-Ketten gruppiert nach Status, je Gruppe die {@code anzahl} neuesten. Die Suche
     * gilt für alle Ketten; {@code gesamt} nennt die Anzahl je Gruppe nach der Suche.
     */
    @GetMapping
    public ResponseEntity<BestellungsUebersichtDto> getUebersicht(
            @RequestParam(value = "token", required = false) String token,
            @RequestParam(value = "anzahl", defaultValue = "" + ANZAHL_STANDARD) int anzahl,
            @RequestParam(value = "suche", required = false) String suche,
            Authentication auth) {
        String suchbegriff = BestellungsKettenSuche.geprueft(suche);
        // Nur Dokumenttypen, die der Angemeldete laut Abteilungsrechten sehen darf (Admin: alle).
        var sichtbareTypen = zugriffService.sichtbareTypen(token, auth);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(bestellungsUebersichtService.ladeUebersicht(sichtbareTypen.get(),
                Math.clamp(anzahl, 1, ANZAHL_MAX), suchbegriff));
    }

    /**
     * Hängt eine Rechnung an eine Bestellung. Mehrfach erlaubt: eine Rechnung an
     * mehreren Lieferscheinen (Teillieferungen), mehrere Rechnungen an einer AB
     * (Teilrechnungen). Danach rutscht die Kette nach „Rechnung zuordnen“ bzw.
     * „Vergangene“.
     */
    @PostMapping("/rechnung-verknuepfen")
    public ResponseEntity<?> rechnungVerknuepfen(@Valid @RequestBody RechnungVerknuepfenRequest request,
            Authentication auth) {
        var sichtbareTypen = zugriffService.sichtbareTypen(null, auth);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!zugriffService.istSichtbar(request.bestellDokumentId(), sichtbareTypen.get())
                || !zugriffService.istSichtbar(request.rechnungDokumentId(), sichtbareTypen.get())) {
            return ResponseEntity.notFound().build();
        }
        try {
            rechnungsVorschlagService.verknuepfe(request.bestellDokumentId(), request.rechnungDokumentId(),
                    benutzerId(auth));
        } catch (NoSuchElementException e) {
            return ResponseEntity.notFound().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", nutzerMeldung(e,
                    "Die Rechnung konnte nicht zugeordnet werden.")));
        }
        return ResponseEntity.ok(Map.of("success", true));
    }

    /**
     * Dokumente aller Arten, bewertet gegen eine Kette – beste zuerst. Für das
     * Fenster „Dokument zur Kette hinzufügen“: So lässt sich ein Werkstoffzeugnis,
     * Lieferschein oder eine Rechnung nachträglich in eine Kette hängen.
     *
     * @param dokumentIds     Dokumente der Kette (eines reicht; auch ein Einzeldokument)
     * @param alleLieferanten auch Dokumente anderer Lieferanten
     * @param typ             nur diese Art; leer = alle
     */
    @GetMapping("/ketten-vorschlaege")
    public ResponseEntity<List<KettenVorschlagDto>> getKettenVorschlaege(
            @RequestParam("dokumentIds") List<Long> dokumentIds,
            @RequestParam(value = "alleLieferanten", defaultValue = "false") boolean alleLieferanten,
            @RequestParam(value = "typ", required = false) LieferantDokumentTyp typ,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        var sichtbareTypen = zugriffService.sichtbareTypen(token, auth);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (dokumentIds == null || dokumentIds.isEmpty() || dokumentIds.size() > MAX_KETTEN_DOKUMENTE
                || dokumentIds.stream().anyMatch(id -> id == null || id <= 0)
                || (typ != null && !KettenVorschlagService.KETTEN_TYPEN.contains(typ))) {
            return ResponseEntity.badRequest().build();
        }
        return bestellungsUebersichtService.kettenVorschlaege(dokumentIds, alleLieferanten, typ, sichtbareTypen.get())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Hängt ein Dokument beliebiger Art an ein Dokument der Kette. Die Richtung
     * (wer Vorgänger ist) ergibt sich aus den Dokumentarten.
     */
    @PostMapping("/ketten-verknuepfen")
    public ResponseEntity<?> kettenVerknuepfen(@Valid @RequestBody KettenVerknuepfenRequest request,
            Authentication auth) {
        var sichtbareTypen = zugriffService.sichtbareTypen(null, auth);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!zugriffService.istSichtbar(request.kettenDokumentId(), sichtbareTypen.get())
                || !zugriffService.istSichtbar(request.dokumentId(), sichtbareTypen.get())) {
            return ResponseEntity.notFound().build();
        }
        try {
            kettenVorschlagService.verknuepfe(request.kettenDokumentId(), request.dokumentId(), benutzerId(auth));
        } catch (NoSuchElementException e) {
            return ResponseEntity.notFound().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", nutzerMeldung(e,
                    "Das Dokument konnte nicht zugeordnet werden.")));
        }
        return ResponseEntity.ok(Map.of("success", true));
    }

    /**
     * „Gehört nicht dazu“: löst alle Verknüpfungen eines Dokuments (zu Vorgängern
     * und Nachfolgern). Der automatische Abgleich verknüpft die gelösten Paare
     * nicht wieder.
     */
    @PostMapping("/abhaengen")
    public ResponseEntity<?> abhaengen(@Valid @RequestBody AbhaengenRequest request, Authentication auth) {
        if (request == null || request.dokumentId() == null || request.dokumentId() <= 0) {
            return ResponseEntity.badRequest().body(Map.of("message", "Dokument fehlt."));
        }
        var sichtbareTypen = zugriffService.sichtbareTypen(null, auth);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!zugriffService.istSichtbar(request.dokumentId(), sichtbareTypen.get())) {
            return ResponseEntity.notFound().build();
        }
        try {
            int geloest = rechnungsVorschlagService.haengeAb(request.dokumentId(), benutzerId(auth));
            return ResponseEntity.ok(Map.of("geloest", geloest));
        } catch (NoSuchElementException e) {
            return ResponseEntity.notFound().build();
        }
    }

    /**
     * Papierrechnung von der Karte hochladen: legt eine Rechnung beim Lieferanten
     * der Bestellung an, hängt sie sofort an das Bestelldokument und liest sie im
     * Hintergrund aus. Erlaubt sind PDF, JPG und PNG bis 25 MB.
     */
    @PostMapping(value = "/rechnung-hochladen", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> rechnungHochladen(
            @RequestParam("datei") MultipartFile datei,
            @RequestParam("bestellDokumentId") Long bestellDokumentId,
            Authentication auth) {
        if (bestellDokumentId == null || bestellDokumentId <= 0) {
            return ResponseEntity.badRequest().body(Map.of("message", "Bestellung fehlt."));
        }
        var sichtbareTypen = zugriffService.sichtbareTypen(null, auth);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!zugriffService.istSichtbar(bestellDokumentId, sichtbareTypen.get())) {
            return ResponseEntity.notFound().build();
        }
        // Angelegt wird eine Rechnung - die darf nur, wer Rechnungen auch sehen darf.
        if (!sichtbareTypen.get().contains(LieferantDokumentTyp.RECHNUNG)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        try {
            LieferantDokument rechnung = lieferantDokumentService.rechnungZuBestellungHochladen(
                    bestellDokumentId, datei, hochladenderMitarbeiter(auth));
            return ResponseEntity.ok(KettenBau.toDokumentRef(rechnung));
        } catch (NoSuchElementException e) {
            return ResponseEntity.notFound().build();
        } catch (IllegalArgumentException | SecurityException e) {
            return ResponseEntity.badRequest().body(Map.of("message",
                    nutzerMeldung(e, "Die Rechnung konnte nicht angelegt werden.")));
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Die Datei konnte nicht gespeichert werden."));
        }
    }

    /** Nur eigene, für Nutzer formulierte Meldungen durchreichen – technische nie. */
    private static String nutzerMeldung(RuntimeException e, String ersatz) {
        return e instanceof BelegAbgelehntException && e.getMessage() != null ? e.getMessage() : ersatz;
    }

    private static Long benutzerId(Authentication auth) {
        return auth != null && auth.getPrincipal() instanceof FrontendUserPrincipal principal
                ? principal.getId() : null;
    }

    private Mitarbeiter hochladenderMitarbeiter(Authentication auth) {
        Long profilId = benutzerId(auth);
        if (profilId == null || frontendUserProfileRepository == null) {
            return null;
        }
        return frontendUserProfileRepository.findById(profilId)
                .map(FrontendUserProfile::getMitarbeiter)
                .orElse(null);
    }

    /**
     * Legt eine Dokumenten-Kette ab (Knopf „Ablegen“): Alle genannten Dokumente gelten als {@code ausgeblendet},
     * eine offene Rechnung darin also nicht mehr als offen – die Kette steht danach unter „Vergangene“.
     * Projekte, Kostenstellen und Zahlungen bleiben unverändert. Erwartet die IDs aller Dokumente der Kette
     * (vom Frontend gebündelt).
     */
    @PostMapping("/ausblenden")
    @Transactional
    public ResponseEntity<?> ausblenden(@Valid @RequestBody AusblendenRequest request, Authentication auth) {
        return setAusgeblendet(request, true, auth);
    }

    /**
     * Holt eine abgelegte Kette zurück. Wo sie danach steht, ergibt sich neu aus ihren Dokumenten: Sind alle
     * Rechnungen zugeordnet, bleibt sie unter „Vergangene“.
     */
    @PostMapping("/einblenden")
    @Transactional
    public ResponseEntity<?> einblenden(@Valid @RequestBody AusblendenRequest request, Authentication auth) {
        return setAusgeblendet(request, false, auth);
    }

    private ResponseEntity<?> setAusgeblendet(AusblendenRequest request, boolean wert, Authentication auth) {
        var sichtbareTypen = zugriffService.sichtbareTypen(null, auth);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        // Nicht sichtbare Dokumente einer Kette bleiben unberührt (und unerwähnt).
        List<LieferantDokument> dokumente = dokumentRepository.findAllById(request.dokumentIds()).stream()
                .filter(d -> sichtbareTypen.get().contains(d.getTyp()))
                .toList();
        for (LieferantDokument d : dokumente) {
            d.setAusgeblendet(wert);
        }
        return ResponseEntity.ok(Map.of(
                "success", true,
                "geaendert", dokumente.size()));
    }

    /**
     * Gibt die Geschäftsdaten eines Dokuments für das Zuordnungs-Fenster zurück. Geändert werden sie nur über
     * {@code PUT /api/lieferant-dokumente/{dokumentId}}. Aus einem Scan entstandene Dokumente bekommen dazu einen
     * Vorschlag für die Kostenstelle.
     */
    @Transactional(readOnly = true)
    @GetMapping("/geschaeftsdaten/{dokId}")
    public ResponseEntity<GeschaeftsdatenDto> getGeschaeftsdaten(@PathVariable Long dokId,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        var sichtbareTypen = zugriffService.sichtbareTypen(token, auth);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        var gd = geschaeftsdokumentRepository.findById(dokId).orElse(null);
        if (gd == null || !istSichtbar(gd, sichtbareTypen.get())) {
            return ResponseEntity.notFound().build();
        }

        GeschaeftsdatenDto dto = new GeschaeftsdatenDto();
        dto.id = gd.getId();
        dto.dokumentTyp = gd.getDokument().getTyp().name();
        dto.dokumentNummer = gd.getDokumentNummer();
        dto.dokumentDatum = gd.getDokumentDatum();
        dto.betragNetto = gd.getBetragNetto();
        dto.betragBrutto = gd.getBetragBrutto();
        
        // Lagerbestellung Flag
        dto.istLagerbestellung = Boolean.TRUE.equals(gd.getLagerbestellung());
        dto.mwstSatz = gd.getMwstSatz();
        dto.liefertermin = gd.getLiefertermin();
        dto.bestellnummer = gd.getBestellnummer();

        // Lieferant-Info
        if (gd.getDokument() != null && gd.getDokument().getLieferant() != null) {
            dto.lieferantId = gd.getDokument().getLieferant().getId();
            dto.lieferantName = gd.getDokument().getLieferant().getLieferantenname();
        }
        Beleg beleg = gd.getDokument().getBeleg();
        if (beleg != null) {
            dto.vorschlagKostenstelle = kostenstellenVorschlag.fuer(beleg);
        }

        return ResponseEntity.ok(dto);
    }

    /**
     * Gibt alle aktiven Kostenstellen zurück.
     */
    @GetMapping("/kostenstellen")
    public ResponseEntity<List<KostenstelleDto>> getKostenstellen() {
        var list = kostenstelleRepository.findByAktivTrueOrderBySortierungAsc().stream()
                .map(k -> new KostenstelleDto(k.getId(), k.getBezeichnung(), k.getTyp().name(), k.getBeschreibung()))
                .toList();
        return ResponseEntity.ok(list);
    }

    /**
     * Ordnet eine Rechnung oder Gutschrift anteilig Projekten zu. Beträge kommen immer positiv an; bei einer
     * Gutschrift speichert der Server sie als Minderung.
     * - Erstellt BestellungProjektZuordnung für die Bestellungsübersicht
     * - Erstellt LieferantDokumentProjektAnteil für Materialkosten/Nachkalkulation
     * - Kopiert das PDF auch als ProjektDokument in die Gruppe EINGANGSRECHNUNGEN
     */
    @PostMapping("/zuordnen")
    public ResponseEntity<?> zuordnenZuProjekten(
            @RequestBody ZuordnungRequest request,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        if (request == null || request.geschaeftsdokumentId == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Geschäftsdokument nicht gefunden"));
        }
        var sichtbareTypen = zugriffService.sichtbareTypen(token, auth);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!zugriffService.istSichtbar(request.geschaeftsdokumentId, sichtbareTypen.get())) {
            return ResponseEntity.notFound().build();
        }
        FrontendUserProfile zugeordnetVon = zuordnungService.zugeordnetVon(belegZugriff.aufrufer(token, auth), auth);
        List<LieferantDokumentZuordnungService.Anteil> anteile = request.projektAnteile == null ? List.of()
                : request.projektAnteile.stream()
                        .filter(Objects::nonNull)
                        .map(a -> new LieferantDokumentZuordnungService.Anteil(a.projektId, a.kostenstelleId,
                                a.betrag, a.prozentanteil, a.beschreibung, a.streckungJahre))
                        .toList();
        try {
            int anzahl = zuordnungService.speichereAnteile(request.geschaeftsdokumentId, anteile, zugeordnetVon);
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Erfolgreich " + anzahl + " Zuordnung(en) gespeichert",
                    "zuordnungen", anzahl));
        } catch (NoSuchElementException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * Markiert eine Rechnung als Lagerbestellung (keine Projektzuordnung nötig).
     */
    @PostMapping("/lagerbestellung/{dokId}")
    @Transactional
    public ResponseEntity<?> markiereAlsLagerbestellung(@PathVariable Long dokId, Authentication auth) {
        var sichtbareTypen = zugriffService.sichtbareTypen(null, auth);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        var gd = geschaeftsdokumentRepository.findById(dokId).orElse(null);
        if (gd == null || !istSichtbar(gd, sichtbareTypen.get())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Geschäftsdokument nicht gefunden"));
        }

        gd.setLagerbestellung(true);
        geschaeftsdokumentRepository.save(gd);

        return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Als Lagerbestellung markiert"));
    }

    /**
     * Hebt die Zuordnung einer Rechnung zu allen Projekten auf.
     * Die Rechnung wird wieder als "Abgeschlossen" angezeigt.
     */
    @DeleteMapping("/zuordnung/{dokId}")
    public ResponseEntity<?> hebeZuordnungAuf(@PathVariable Long dokId, Authentication auth) {
        var sichtbareTypen = zugriffService.sichtbareTypen(null, auth);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!zugriffService.istSichtbar(dokId, sichtbareTypen.get())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Geschäftsdokument nicht gefunden"));
        }
        try {
            zuordnungService.hebeZuordnungAuf(dokId);
        } catch (NoSuchElementException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
        return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Zuordnung aufgehoben - Rechnung wieder in 'Abgeschlossen'"));
    }

    /**
     * Gibt die Zuordnungen für ein Geschäftsdokument zurück.
     */
    @GetMapping("/zuordnungen/{dokId}")
    public ResponseEntity<List<ZuordnungDto>> getZuordnungen(@PathVariable Long dokId,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        var sichtbareTypen = zugriffService.sichtbareTypen(token, auth);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        var gd = geschaeftsdokumentRepository.findById(dokId).orElse(null);
        if (gd == null || !istSichtbar(gd, sichtbareTypen.get())) {
            return ResponseEntity.ok(Collections.emptyList());
        }

        List<LieferantDokumentProjektAnteil> anteile = projektAnteilRepository.findByDokumentId(gd.getDokument().getId());

        // Gleiche Abbildung wie in den Listen, damit u. a. die Streckung beim Speichern erhalten bleibt.
        List<ZuordnungDto> dtos = anteile.stream().map(this::toZuordnungDto).toList();

        return ResponseEntity.ok(dtos);
    }

    private ZuordnungDto toZuordnungDto(LieferantDokumentProjektAnteil a) {
        ZuordnungDto dto = new ZuordnungDto();
        dto.id = a.getId();
        dto.quelle = "LIEFERANT_DOKUMENT";
        if (a.getProjekt() != null) {
            dto.projektId = a.getProjekt().getId();
            dto.projektName = a.getProjekt().getBauvorhaben();
            dto.projektAuftragsnummer = ProjektKennzeichen.auftragsnummer(a.getProjekt());
            dto.projektKunde = ProjektKennzeichen.kunde(a.getProjekt());
        }
        if (a.getKostenstelle() != null) {
            dto.kostenstelleId = a.getKostenstelle().getId();
            dto.kostenstelleName = a.getKostenstelle().getBezeichnung();
        }
        dto.betrag = a.getWirksamerBetrag();
        dto.prozentanteil = a.getProzent() != null ? BigDecimal.valueOf(a.getProzent()) : null;
        dto.beschreibung = a.getBeschreibung();
        dto.streckungJahre = a.getStreckungJahre();
        dto.streckungStartJahr = a.getStreckungStartJahr();
        dto.jahresanteil = a.getJahresanteil();
        if (a.getZugeordnetAm() != null) {
            dto.zugeordnetAm = a.getZugeordnetAm();
        } else if (a.getDokument().getUploadDatum() != null) {
            dto.zugeordnetAm = a.getDokument().getUploadDatum();
        }
        if (a.getZugeordnetVon() != null) {
            dto.zugeordnetVonName = a.getZugeordnetVon().getDisplayName();
        }
        if (a.getDokument().getLieferant() != null) {
            dto.lieferantName = a.getDokument().getLieferant().getLieferantenname();
        }
        if (a.getDokument().getGeschaeftsdaten() != null) {
            dto.geschaeftsdokumentId = a.getDokument().getGeschaeftsdaten().getId();
            dto.bestellnummer = a.getDokument().getGeschaeftsdaten().getBestellnummer();
            dto.dokumentDatum = a.getDokument().getGeschaeftsdaten().getDokumentDatum();
        }
        dto.dokumentId = a.getDokument().getId();
        return dto;
    }

    private static boolean istSichtbar(LieferantGeschaeftsdokument gd, Set<LieferantDokumentTyp> sichtbareTypen) {
        return gd.getDokument() != null && sichtbareTypen.contains(gd.getDokument().getTyp());
    }

    // ========== DTOs ==========

    public record AusblendenRequest(
            @NotEmpty
            @Size(max = 500)
            List<Long> dokumentIds) {
    }

    public record RechnungVerknuepfenRequest(
            @NotNull @Positive Long bestellDokumentId,
            @NotNull @Positive Long rechnungDokumentId) {
    }

    public record AbhaengenRequest(@NotNull @Positive Long dokumentId) {
    }

    public record KettenVerknuepfenRequest(
            @NotNull @Positive Long kettenDokumentId,
            @NotNull @Positive Long dokumentId) {
    }

    public static class ZuordnungRequest {
        public Long geschaeftsdokumentId;
        public List<ProjektAnteil> projektAnteile;
    }

    public record KostenstelleDto(Long id, String bezeichnung, String typ, String beschreibung) {}
}
