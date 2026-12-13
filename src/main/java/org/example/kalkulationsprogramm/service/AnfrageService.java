package org.example.kalkulationsprogramm.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageDokument;
import org.example.kalkulationsprogramm.domain.AnfrageGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.DokumentFreigabe;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailBezug;
import org.example.kalkulationsprogramm.domain.FreigabeStatus;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageErstellenDto;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageListenFilter;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageResponseDto;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageSeiteResponseDto;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.EmailReiterRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AnfrageService {
    private static final Logger log = LoggerFactory.getLogger(AnfrageService.class);

    private final AnfrageRepository anfrageRepository;
    private final DateiSpeicherService dateiSpeicherService;
    private final AnfrageDokumentRepository anfrageDokumentRepository;
    private final KundeRepository kundeRepository;
    private final EmailRepository emailRepository;
    private final EmailReiterRepository emailReiterRepository;
    private final ProjektRepository projektRepository;
    private final AusgangsGeschaeftsDokumentRepository ausgangsGeschaeftsDokumentRepository;
    private final Path mailAttachmentBaseDir;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;
    private final AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService;
    private final DokumentFreigabeService dokumentFreigabeService;
    private final TransactionTemplate transaktion;
    private final ProjektpreisService projektpreisService;

    public AnfrageService(AnfrageRepository anfrageRepository,
            DateiSpeicherService dateiSpeicherService,
            AnfrageDokumentRepository anfrageDokumentRepository,
            KundeRepository kundeRepository,
            EmailRepository emailRepository,
            EmailReiterRepository emailReiterRepository,
            ProjektRepository projektRepository,
            AusgangsGeschaeftsDokumentRepository ausgangsGeschaeftsDokumentRepository,
            @Value("${file.mail-attachment-dir}") String mailAttachmentDir,
            org.springframework.context.ApplicationEventPublisher eventPublisher,
            AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService,
            DokumentFreigabeService dokumentFreigabeService,
            TransactionTemplate transaktion,
            ProjektpreisService projektpreisService) {
        this.anfrageRepository = anfrageRepository;
        this.dateiSpeicherService = dateiSpeicherService;
        this.anfrageDokumentRepository = anfrageDokumentRepository;
        this.kundeRepository = kundeRepository;
        this.emailRepository = emailRepository;
        this.emailReiterRepository = emailReiterRepository;
        this.projektRepository = projektRepository;
        this.ausgangsGeschaeftsDokumentRepository = ausgangsGeschaeftsDokumentRepository;
        this.mailAttachmentBaseDir = (mailAttachmentDir == null || mailAttachmentDir.isBlank()) ? null
                : Path.of(mailAttachmentDir).toAbsolutePath().normalize().resolve("email");
        this.eventPublisher = eventPublisher;
        this.ausgangsGeschaeftsDokumentService = ausgangsGeschaeftsDokumentService;
        this.dokumentFreigabeService = dokumentFreigabeService;
        this.transaktion = transaktion;
        this.projektpreisService = projektpreisService;
    }

    public AnfrageResponseDto erstelleAnfrage(AnfrageErstellenDto dto) {
        return erstelleAnfrage(dto, null);
    }

    public AnfrageResponseDto erstelleAnfrage(AnfrageErstellenDto dto, MultipartFile imageFile) {
        Anfrage anfrage = new Anfrage();
        hydrateDtoFromKunde(dto, anfrage);
        anfrage.setBauvorhaben(dto.getBauvorhaben());
        anfrage.setAnlegedatum(dto.getAnlegedatum() != null ? dto.getAnlegedatum() : LocalDate.now());
        anfrage.setProjektStrasse(dto.getProjektStrasse());
        anfrage.setProjektPlz(dto.getProjektPlz());
        anfrage.setProjektOrt(dto.getProjektOrt());
        anfrage.setKurzbeschreibung(dto.getKurzbeschreibung());
        // Der Betrag wird bewusst nicht von Hand erfasst: Er kommt ausschließlich aus
        // den Geschäftsdokumenten (Angebot/AB bzw. hochgeladenes ZUGFeRD-Angebot) –
        // siehe ProjektpreisService.aktualisiereAnfragePreisAusDokumenten().
        if (dto.getAbgeschlossen() != null) {
            anfrage.setAbgeschlossen(dto.getAbgeschlossen());
        }
        if (imageFile != null && !imageFile.isEmpty()) {
            String bildWebPfad = dateiSpeicherService.speichereBild(imageFile);
            anfrage.setBildUrl(bildWebPfad);
        }

        // Anfrage-spezifische E-Mail-Adressen persistieren
        if (dto.getKundenEmails() != null && !dto.getKundenEmails().isEmpty()) {
            anfrage.getKundenEmails().clear();
            anfrage.getKundenEmails().addAll(dto.getKundenEmails());
        }

        anfrageRepository.save(anfrage);
        publishEmailBackfillEvent(anfrage, dto, true);

        return mapToDto(anfrage);
    }

    public List<AnfrageResponseDto> alle() {
        return anfrageRepository.findAllWithKundenEmails().stream()
                .filter(anfrage -> anfrage.getProjekt() == null)
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    public List<AnfrageResponseDto> suche(Integer jahr,
            String kundenname,
            String bauvorhaben,
            String anfragesnummer,
            String q,
            boolean nurOhneProjekt) {
        // If freitext query is provided, use the comprehensive search
        String freitext = trimToNull(q);
        if (freitext != null) {
            // First get all matching by freitext
            List<Anfrage> freittextResults = anfrageRepository.searchByBauvorhabenOrKundeOrEmail(freitext);

            // Then filter by year if provided
            LocalDate startDate = null;
            LocalDate endDate = null;
            if (jahr != null) {
                startDate = LocalDate.of(jahr, 1, 1);
                endDate = LocalDate.of(jahr, 12, 31);
            }

            final LocalDate finalStartDate = startDate;
            final LocalDate finalEndDate = endDate;

            return freittextResults.stream()
                    .filter(a -> {
                        if (nurOhneProjekt && a.getProjekt() != null) return false;
                        if (finalStartDate == null || finalEndDate == null)
                            return true;
                        LocalDate anlegedatum = a.getAnlegedatum();
                        if (anlegedatum == null)
                            return false;
                        return !anlegedatum.isBefore(finalStartDate) && !anlegedatum.isAfter(finalEndDate);
                    })
                    .map(this::mapToDto)
                    .collect(Collectors.toList());
        }

        boolean noFilters = (jahr == null)
                && (kundenname == null || kundenname.isBlank())
                && (bauvorhaben == null || bauvorhaben.isBlank())
                && (anfragesnummer == null || anfragesnummer.isBlank());
        if (noFilters) {
            if (nurOhneProjekt) {
                return alle();
            }
            return anfrageRepository.findAllWithKundenEmails().stream()
                    .map(this::mapToDto)
                    .collect(Collectors.toList());
        }

        LocalDate startDate = null;
        LocalDate endDate = null;
        if (jahr != null) {
            startDate = LocalDate.of(jahr, 1, 1);
            endDate = LocalDate.of(jahr, 12, 31);
        }

        String kn = trimToNull(kundenname);
        String bv = trimToNull(bauvorhaben);
        String anr = trimToNull(anfragesnummer);

        return anfrageRepository.search(kn, bv, startDate, endDate, anr).stream()
                .filter(a -> !nurOhneProjekt || a.getProjekt() == null)
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    /**
     * Paginierte Variante von {@link #suche}. Lädt zunächst alle passenden Entities,
     * sortiert sie nach createdAt absteigend (neueste zuerst) und mappt anschliessend
     * nur den angeforderten Seitenausschnitt – dadurch sparen wir die teuren
     * Per-Anfrage-Folgequeries im Mapping (siehe {@code mapToDto}) für alle Datensätze
     * ausserhalb der aktuellen Seite.
     * <p>
     * Mittel-/langfristig sollte die DB selbst paginieren (Repository mit
     * {@code Pageable}/{@code Sort.by("createdAt").descending()} + Batch-Fetch der
     * Anfragesnummern). Dieser In-Memory-Slice ist die kurzfristige Mitigation
     * für das N+1-Problem im DTO-Mapping.
     */
    public AnfrageSeiteResponseDto sucheSeite(Integer jahr,
            String kundenname,
            String bauvorhaben,
            String anfragesnummer,
            String q,
            boolean nurOhneProjekt,
            int page,
            int size) {
        return sucheSeite(jahr, kundenname, bauvorhaben, anfragesnummer, q, nurOhneProjekt, null, page, size);
    }

    /**
     * Wie {@link #sucheSeite(Integer, String, String, String, String, boolean, int, int)},
     * zusätzlich mit Filter über den Angebots-Status (digitale Freigabe). Der Filter greift
     * <b>vor</b> der Paginierung – nur so landen alle Treffer auf den vorderen Seiten,
     * statt bloss innerhalb der bereits geladenen Seite ausgedünnt zu werden.
     */
    public AnfrageSeiteResponseDto sucheSeite(Integer jahr,
            String kundenname,
            String bauvorhaben,
            String anfragesnummer,
            String q,
            boolean nurOhneProjekt,
            String freigabe,
            int page,
            int size) {
        return sucheSeiteGefiltert(jahr, kundenname, bauvorhaben, anfragesnummer, q, nurOhneProjekt,
                AnfrageListenFilter.nurFreigabe(freigabe), page, size);
    }

    /**
     * Seitenliste der Anfragen-Übersicht mit allen Filtern (Angebots-Status,
     * offen/beendet, Webseite/manuell) und Sortierung nach Anlegezeitpunkt.
     * Gefiltert und sortiert wird <b>vor</b> der Paginierung, damit jede Seite
     * zur gesamten Trefferliste passt.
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
                    AnfrageResponseDto dto = mapToDto(a);
                    dto.setAusWebseite(a.getId() != null && webseitenIds.contains(a.getId()));
                    return dto;
                })
                .collect(Collectors.toList());

        return new AnfrageSeiteResponseDto(mapped, gesamt, seite, seitenGroesse);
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
     * Gemeinsame Filterlogik für {@link #suche} und {@link #sucheSeite}: liefert die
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
            final LocalDate sd = startDate;
            final LocalDate ed = endDate;
            return anfrageRepository.searchByBauvorhabenOrKundeOrEmail(freitext).stream()
                    .filter(a -> {
                        if (nurOhneProjekt && a.getProjekt() != null) return false;
                        if (sd == null || ed == null) return true;
                        LocalDate anlegedatum = a.getAnlegedatum();
                        if (anlegedatum == null) return false;
                        return !anlegedatum.isBefore(sd) && !anlegedatum.isAfter(ed);
                    })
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
        Set<FreigabeStatus> erlaubteStatus = switch (wunsch.toLowerCase(java.util.Locale.ROOT)) {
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
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toList());
        Map<Long, DokumentFreigabe> freigabenProAnfrage = dokumentFreigabeService.findJuengsteProAnfrage(ids);

        return anfragen.stream()
                .filter(a -> {
                    DokumentFreigabe f = a.getId() != null ? freigabenProAnfrage.get(a.getId()) : null;
                    return f != null && erlaubteStatus.contains(f.getStatus());
                })
                .collect(Collectors.toList());
    }

    public List<Integer> verfuegbareAnlegeJahre() {
        List<Integer> jahre = anfrageRepository.findDistinctAnlegedatumJahre();
        return jahre != null ? jahre : List.of();
    }

    private String trimToNull(String s) {
        if (s == null)
            return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    public Anfrage finde(Long id) {
        return anfrageRepository.findById(id).orElse(null);
    }

    public AnfrageResponseDto findeDto(Long id) {
        projektpreisService.aktualisiereAnfragePreisAusDokumenten(id);
        return anfrageRepository.findById(id).map(anfrage -> {
            AnfrageResponseDto dto = mapToDto(anfrage);
            dto.setEmailAnzahl(emailReiterRepository.anzahlVerlaeufe(EmailBezug.ANFRAGE, anfrage.getId()));
            return dto;
        }).orElse(null);
    }

    public AnfrageResponseDto aktualisiereAnfrage(Long id, AnfrageErstellenDto dto) {
        return aktualisiereAnfrage(id, dto, null);
    }

    /**
     * Übernimmt nur die Felder, die der Aufruf mitschickt. Ein fehlendes Feld
     * ({@code null}) lässt den gespeicherten Wert stehen – sonst löscht z. B. der
     * Bearbeiten-Dialog, der die Beschreibung gar nicht kennt, den Text aus dem
     * Webseiten-Formular. Leeren geht über einen leeren Text ({@code ""}).
     * Den Betrag gibt es hier nicht – er kommt nur aus den Geschäftsdokumenten.
     */
    public AnfrageResponseDto aktualisiereAnfrage(Long id, AnfrageErstellenDto dto, MultipartFile imageFile) {
        return anfrageRepository.findById(id).map(a -> {
            hydrateDtoFromKunde(dto, a);
            if (dto.getBauvorhaben() != null) {
                a.setBauvorhaben(dto.getBauvorhaben());
            }
            if (dto.getProjektStrasse() != null) {
                a.setProjektStrasse(dto.getProjektStrasse());
            }
            if (dto.getProjektPlz() != null) {
                a.setProjektPlz(dto.getProjektPlz());
            }
            if (dto.getProjektOrt() != null) {
                a.setProjektOrt(dto.getProjektOrt());
            }
            if (dto.getKurzbeschreibung() != null) {
                a.setKurzbeschreibung(dto.getKurzbeschreibung());
            }
            if (dto.getAbgeschlossen() != null) {
                a.setAbgeschlossen(dto.getAbgeschlossen());
            }
            if (dto.getAnlegedatum() != null) {
                a.setAnlegedatum(dto.getAnlegedatum());
            }
            if (imageFile != null && !imageFile.isEmpty()) {
                if (a.getBildUrl() != null && !a.getBildUrl().isBlank()) {
                    try {
                        dateiSpeicherService.loescheBild(a.getBildUrl());
                    } catch (Exception ignored) {
                    }
                }
                String bildWebPfad = dateiSpeicherService.speichereBild(imageFile);
                a.setBildUrl(bildWebPfad);
            }

            // Anfrage-spezifische E-Mail-Adressen aktualisieren
            if (dto.getKundenEmails() != null) {
                a.getKundenEmails().clear();
                a.getKundenEmails().addAll(dto.getKundenEmails());
            }

            anfrageRepository.save(a);
            publishEmailBackfillEvent(a, dto, false);

            return mapToDto(a);
        }).orElse(null);
    }

    /**
     * Haken "Beendet" setzen oder entfernen, ohne die übrigen Felder anzufassen.
     *
     * @return die geänderte Anfrage oder {@code null}, wenn es sie nicht gibt
     */
    public AnfrageResponseDto setzeAbgeschlossen(Long id, boolean abgeschlossen) {
        return anfrageRepository.findById(id).map(a -> {
            a.setAbgeschlossen(abgeschlossen);
            anfrageRepository.save(a);
            return mapToDto(a);
        }).orElse(null);
    }

    private void hydrateDtoFromKunde(AnfrageErstellenDto dto, Anfrage anfrage) {
        if (dto == null || dto.getKundenId() == null || dto.getKundenId() <= 0) {
            return;
        }
        Kunde kunde = kundeRepository.findById(dto.getKundenId()).orElse(null);
        if (kunde == null) {
            // Kundenwahl ist bei Anfragenn optional – wenn kein gültiger Kunde gewählt
            // wurde, einfach fortfahren.
            return;
        }
        // Neue Anfrage oder Wechsel auf einen gesperrten Kunden ablehnen; bestehende,
        // aufbewahrte Anfragen dieses Kunden bleiben bearbeitbar.
        if (anfrage.getKunde() == null || !kunde.getId().equals(anfrage.getKunde().getId())) {
            KundeDatenschutzService.pruefeNichtGesperrt(kunde);
        }
        // Setze die Kunde-Beziehung auf dem Anfrage (foreign key)
        anfrage.setKunde(kunde);

        if (!StringUtils.hasText(dto.getKunde())) {
            dto.setKunde(kunde.getName());
        }
        if (!StringUtils.hasText(dto.getKundennummer())) {
            dto.setKundennummer(kunde.getKundennummer());
        }
        if ((dto.getKundenEmails() == null || dto.getKundenEmails().isEmpty()) && kunde.getKundenEmails() != null) {
            dto.setKundenEmails(new ArrayList<>(kunde.getKundenEmails()));
        }
    }

    private void publishEmailBackfillEvent(Anfrage anfrage, AnfrageErstellenDto dto, boolean isNew) {
        try {
            List<String> kundenEmails = dto.getKundenEmails();
            if (kundenEmails != null && !kundenEmails.isEmpty()) {
                if (isNew) {
                    eventPublisher.publishEvent(
                            org.example.kalkulationsprogramm.event.EmailAddressChangedEvent.forNewEntity(
                                    org.example.kalkulationsprogramm.event.EmailAddressChangedEvent.EntityType.ANFRAGE,
                                    anfrage.getId(),
                                    kundenEmails));
                } else {
                    eventPublisher.publishEvent(
                            org.example.kalkulationsprogramm.event.EmailAddressChangedEvent.forAddressChange(
                                    org.example.kalkulationsprogramm.event.EmailAddressChangedEvent.EntityType.ANFRAGE,
                                    anfrage.getId(),
                                    kundenEmails,
                                    kundenEmails));
                }
            }
        } catch (Exception e) {
            // Silent fallback – email backfill is non-critical
        }
    }

    public void speichereEmail(Anfrage anfrage, String email) {
        if (anfrage.getKunde() != null && email != null && !email.isBlank()) {
            Kunde kunde = anfrage.getKunde();
            if (!kunde.getKundenEmails().contains(email)) {
                kunde.getKundenEmails().add(email);
                kundeRepository.save(kunde); // Update Customer with new email
            }
        }
        anfrage.setEmailVersandDatum(LocalDate.now());
        anfrageRepository.save(anfrage);
    }

    public Anfrage speichere(Anfrage anfrage) {
        return anfrageRepository.save(anfrage);
    }

    public AnfrageResponseDto updateAnfrageKurzbeschreibung(Long id, String kurzbeschreibung) {
        return anfrageRepository.findById(id).map(a -> {
            a.setKurzbeschreibung(kurzbeschreibung);
            anfrageRepository.save(a);
            return mapToDto(a);
        }).orElse(null);
    }

    public boolean loesche(Long id) {
        return anfrageRepository.findById(id).map(a -> {
            List<AnfrageDokument> docs = anfrageDokumentRepository.findByAnfrageId(a.getId());
            for (AnfrageDokument d : docs) {
                try {
                    dateiSpeicherService.loescheAnfrageDatei(d.getId());
                } catch (Exception ignored) {
                }
            }
            Long projektId = a.getProjekt() != null ? a.getProjekt().getId() : null;
            deleteEmailAttachmentsDirectory(a.getId());
            anfrageRepository.delete(a);
            if (projektId != null) {
                dateiSpeicherService.aktualisiereProjektFinanzstatus(projektId);
            }
            return true;
        }).orElse(false);
    }

    public enum LoeschGrund {
        OK,
        NICHT_GEFUNDEN,
        EMAIL_VORHANDEN,
        DATEI_VORHANDEN,
        GESCHAEFTSDOKUMENT_VORHANDEN,
        EMAIL_VERSENDET,
        BENUTZER_NOTIZ_VORHANDEN,
        IN_PROJEKT_UMGEWANDELT
    }

    public record LoeschResult(LoeschGrund grund, boolean kundeMitgeloescht, String hinweis) {
        public boolean ok() { return grund == LoeschGrund.OK; }
    }

    /**
     * Löscht eine Anfrage nur, wenn noch nichts Geschäftsrelevantes dranhängt
     * (keine Postfach-Mails, keine Geschäftsdokumente, kein E-Mail-Versand,
     * keine Notiz von einem echten Mitarbeiter, nicht in ein Projekt
     * umgewandelt). Bilder/Notizen vom Funnel-System dürfen vorhanden sein.
     *
     * <p>Wenn {@code cascadeKunde} gesetzt ist und der Kunde nach dem Löschen
     * keine weitere Anfrage und kein Projekt mehr hätte, wird er ebenfalls
     * gelöscht (typisch für Spaß-Funnel-Anfragen mit frischem Phantom-Kunden).
     *
     * <p>Bewusst zwei Transaktionen: erst die Anfrage, dann der Kunde. Hängt der
     * Kunde noch an anderen Daten (Lieferantenrechnung, Kalender ...), scheitert
     * nur dessen Löschen - die Anfrage bleibt gelöscht. In EINER Transaktion ginge
     * das nicht: Nach dem Datenbankfehler wäre sie verloren (PostgreSQL bricht
     * die Transaktion ab).
     */
    public LoeschResult loescheMitPruefung(Long id, boolean cascadeKunde) {
        AnfrageGeloescht geloescht = transaktion.execute(status -> loescheAnfrage(id));
        if (geloescht == null || !geloescht.ergebnis().ok() || !cascadeKunde || geloescht.kundeId() == null) {
            return geloescht != null ? geloescht.ergebnis()
                    : new LoeschResult(LoeschGrund.NICHT_GEFUNDEN, false, "Anfrage existiert nicht (mehr).");
        }
        boolean kundeWeg = loescheKundeFallsVerwaist(geloescht.kundeId());
        return new LoeschResult(LoeschGrund.OK, kundeWeg,
                kundeWeg ? "Anfrage und verwaister Kunde gelöscht."
                         : "Anfrage gelöscht.");
    }

    private record AnfrageGeloescht(LoeschResult ergebnis, Long kundeId) { }

    /** Prüft und löscht die Anfrage (läuft in der Transaktion von {@link #loescheMitPruefung}). */
    private AnfrageGeloescht loescheAnfrage(Long id) {
        Anfrage anfrage = anfrageRepository.findById(id).orElse(null);
        if (anfrage == null) {
            return new AnfrageGeloescht(new LoeschResult(LoeschGrund.NICHT_GEFUNDEN, false,
                    "Anfrage existiert nicht (mehr)."), null);
        }
        if (anfrage.getProjekt() != null) {
            return new AnfrageGeloescht(new LoeschResult(LoeschGrund.IN_PROJEKT_UMGEWANDELT, false,
                    "Anfrage ist bereits in ein Projekt umgewandelt – Löschen nicht möglich."), null);
        }
        if (anfrage.getEmailVersandDatum() != null) {
            return new AnfrageGeloescht(new LoeschResult(LoeschGrund.EMAIL_VERSENDET, false,
                    "Es wurde bereits eine E-Mail zu dieser Anfrage versendet."), null);
        }
        // Die automatische Eingangsbestätigung einer Webseiten-Anfrage ist keine Korrespondenz:
        // Sie sperrt das Löschen nicht und bleibt danach unter „Gesendet“ stehen (Issue #272).
        List<Email> emails = emailRepository.findByAnfrageOrderBySentAtDesc(anfrage);
        if (emails.stream().anyMatch(e -> !e.isAutomatischeBestaetigung())) {
            return new AnfrageGeloescht(new LoeschResult(LoeschGrund.EMAIL_VORHANDEN, false,
                    "An dieser Anfrage hängen bereits E-Mails – nicht löschbar."), null);
        }

        List<AnfrageDokument> docs = anfrageDokumentRepository.findByAnfrageId(anfrage.getId());
        boolean hatGeschaeftsdokument = docs.stream()
                .anyMatch(d -> d instanceof AnfrageGeschaeftsdokument);
        if (hatGeschaeftsdokument) {
            return new AnfrageGeloescht(new LoeschResult(LoeschGrund.GESCHAEFTSDOKUMENT_VORHANDEN, false,
                    "An dieser Anfrage hängen Angebote/Auftragsbestätigungen."), null);
        }
        if (!docs.isEmpty()) {
            return new AnfrageGeloescht(new LoeschResult(LoeschGrund.DATEI_VORHANDEN, false,
                    "An dieser Anfrage hängen Dateien – bitte zuerst entfernen."), null);
        }
        if (!ausgangsGeschaeftsDokumentRepository.findByAnfrageIdOrderByDatumDesc(anfrage.getId()).isEmpty()) {
            return new AnfrageGeloescht(new LoeschResult(LoeschGrund.GESCHAEFTSDOKUMENT_VORHANDEN, false,
                    "An dieser Anfrage hängen ausgehende Geschäftsdokumente."), null);
        }

        boolean nurFunnelNotizen = anfrage.getNotizen() == null || anfrage.getNotizen().stream()
                .allMatch(n -> n.getMitarbeiter() != null
                        && AnfrageFunnelService.SYSTEM_MITARBEITER_KENNUNG.equals(n.getMitarbeiter().getSystemKennung()));
        if (!nurFunnelNotizen) {
            return new AnfrageGeloescht(new LoeschResult(LoeschGrund.BENUTZER_NOTIZ_VORHANDEN, false,
                    "Es wurden bereits Bautagebuch-Notizen erfasst."), null);
        }

        Kunde kunde = anfrage.getKunde();

        for (AnfrageDokument d : docs) {
            try {
                dateiSpeicherService.loescheAnfrageDatei(d.getId());
            } catch (Exception ignored) {
            }
        }
        // Funnel-Bautagebuch: Notizen werden per Cascade entfernt, die physischen
        // Bild-Dateien hängen aber im uploads-Verzeichnis und müssen separat weg.
        if (anfrage.getNotizen() != null) {
            anfrage.getNotizen().stream()
                    .filter(n -> n.getBilder() != null)
                    .flatMap(n -> n.getBilder().stream())
                    .forEach(bild -> {
                        try {
                            dateiSpeicherService.loescheBild("/api/images/" + bild.getGespeicherterDateiname());
                        } catch (Exception ignored) {
                        }
                    });
        }
        for (Email bestaetigung : emails) {
            bestaetigung.clearAssignment();
            emailRepository.save(bestaetigung);
        }
        deleteEmailAttachmentsDirectory(anfrage.getId());
        anfrageRepository.delete(anfrage);
        anfrageRepository.flush();

        return new AnfrageGeloescht(new LoeschResult(LoeschGrund.OK, false, "Anfrage gelöscht."),
                kunde != null ? kunde.getId() : null);
    }

    /**
     * Löscht den Kunden in einer eigenen Transaktion, wenn er weder Anfragen noch
     * Projekte mehr hat. Hängt er noch an anderen Daten, wirft die Datenbank -
     * dann bleibt er einfach bestehen.
     */
    private boolean loescheKundeFallsVerwaist(Long kundeId) {
        // Immer eine eigene Transaktion - auch falls jemand die Methode spaeter in
        // eine aeussere Transaktion einbettet
        TransactionTemplate eigeneTransaktion = new TransactionTemplate(transaktion.getTransactionManager());
        eigeneTransaktion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            return Boolean.TRUE.equals(eigeneTransaktion.execute(status -> {
                if (!anfrageRepository.findByKundeId(kundeId).isEmpty()
                        || !projektRepository.findByKundenId_Id(kundeId).isEmpty()) {
                    return false;
                }
                Kunde kunde = kundeRepository.findById(kundeId).orElse(null);
                if (kunde == null) {
                    return false;
                }
                kundeRepository.delete(kunde);
                // Fremdschluessel-Fehler hier ausloesen, nicht erst beim Commit
                kundeRepository.flush();
                return true;
            }));
        } catch (DataIntegrityViolationException e) {
            log.info("Kunde {} bleibt bestehen - er wird noch von anderen Daten verwendet.", kundeId);
            return false;
        }
    }

    private AnfrageResponseDto mapToDto(Anfrage a) {
        AnfrageResponseDto dto = new AnfrageResponseDto();
        dto.setId(a.getId());
        if (a.getKunde() != null) {
            dto.setKundenId(a.getKunde().getId());
            dto.setKundenName(a.getKunde().getName());
            dto.setKundennummer(a.getKunde().getKundennummer());
            dto.setKundenEmails(a.getKunde().getKundenEmails());
            // Merge Anfrage-spezifische E-Mails dazu
            if (a.getKundenEmails() != null && !a.getKundenEmails().isEmpty()) {
                java.util.Set<String> merged = new java.util.LinkedHashSet<>(dto.getKundenEmails() != null ? dto.getKundenEmails() : java.util.Collections.emptyList());
                merged.addAll(a.getKundenEmails());
                dto.setKundenEmails(new java.util.ArrayList<>(merged));
            }
            // Expanded
            dto.setKundenStrasse(a.getKunde().getStrasse());
            dto.setKundenPlz(a.getKunde().getPlz());
            dto.setKundenOrt(a.getKunde().getOrt());
            dto.setKundenTelefon(a.getKunde().getTelefon());
            dto.setKundenMobiltelefon(a.getKunde().getMobiltelefon());
            dto.setKundenAnsprechpartner(a.getKunde().getAnsprechspartner());
            // Anrede als String-Name des Enum übertragen
            dto.setKundenAnrede(a.getKunde().getAnrede() != null ? a.getKunde().getAnrede().name() : null);
        }
        dto.setBauvorhaben(a.getBauvorhaben());
        // dto values already set above based on getKunde()

        dto.setBetrag(a.getBetrag());
        dto.setEmailVersandDatum(a.getEmailVersandDatum());
        dto.setAnlegedatum(a.getAnlegedatum());
        dto.setBildUrl(a.getBildUrl());
        dto.setProjektStrasse(a.getProjektStrasse());
        dto.setProjektPlz(a.getProjektPlz());
        dto.setProjektOrt(a.getProjektOrt());
        dto.setKurzbeschreibung(a.getKurzbeschreibung());
        dto.setAbgeschlossen(a.isAbgeschlossen());
        dto.setCreatedAt(a.getCreatedAt());

        if (a.getProjekt() != null) {
            dto.setProjektId(a.getProjekt().getId());
        }
        anfrageDokumentRepository.findByAnfrageId(a.getId()).stream()
                .filter(AnfrageGeschaeftsdokument.class::isInstance)
                .map(AnfrageGeschaeftsdokument.class::cast)
                .filter(d -> d.getGeschaeftsdokumentart() != null
                        && d.getGeschaeftsdokumentart().toLowerCase().contains("anfrage"))
                .findFirst()
                .ifPresent(d -> dto.setAnfragesnummer(d.getDokumentid()));

        // Anfragesnummer aus AusgangsGeschaeftsDokument ableiten (hat Priorität)
        String anfragesnummerNeu = ausgangsGeschaeftsDokumentService.resolveAnfragesnummer(a.getId());
        if (anfragesnummerNeu != null) {
            dto.setAnfragesnummer(anfragesnummerNeu);
        }

        // Legacy lookup code removed
        return dto;
    }

    // resolveKundenId removed

    private void deleteEmailAttachmentsDirectory(Long anfrageId) {
        if (anfrageId == null || mailAttachmentBaseDir == null) {
            return;
        }
        Path directory = mailAttachmentBaseDir.resolve(String.valueOf(anfrageId));
        if (!Files.exists(directory)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(directory)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }
}
