package org.example.kalkulationsprogramm.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.service.nummern.AnfrageNummern;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.EmailBezug;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageErstellenDto;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageResponseDto;
import org.example.kalkulationsprogramm.mapper.AnfrageDtoMapper;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.EmailReiterRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;

/**
 * Anlegen, Lesen und Ändern von Anfragen. Suche und Seitenliste liegen in {@link AnfrageSuche}, das
 * Löschen in {@link AnfrageLoeschService}, das Antwort-DTO baut {@link AnfrageDtoMapper}.
 */
@Service
@RequiredArgsConstructor
public class AnfrageService {

    private final AnfrageRepository anfrageRepository;
    private final DateiSpeicherService dateiSpeicherService;
    private final KundeRepository kundeRepository;
    private final EmailReiterRepository emailReiterRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ProjektpreisService projektpreisService;
    private final AnfrageDtoMapper anfrageDtoMapper;
    private final AnfrageNummern anfrageNummern;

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
        // Anfrage-spezifische E-Mail-Adressen persistieren
        if (dto.getKundenEmails() != null && !dto.getKundenEmails().isEmpty()) {
            anfrage.getKundenEmails().clear();
            anfrage.getKundenEmails().addAll(dto.getKundenEmails());
        }

        anfrageNummern.speichereMitNummer(anfrage, neu -> {
            if (imageFile != null && !imageFile.isEmpty()) {
                neu.setBildUrl(dateiSpeicherService.speichereBild(imageFile));
            }
        });
        publishEmailBackfillEvent(anfrage, dto, true);

        return anfrageDtoMapper.zuDto(anfrage);
    }

    public Anfrage finde(Long id) {
        return anfrageRepository.findById(id).orElse(null);
    }

    public AnfrageResponseDto findeDto(Long id) {
        projektpreisService.aktualisiereAnfragePreisAusDokumenten(id);
        return anfrageRepository.findById(id).map(anfrage -> {
            AnfrageResponseDto dto = anfrageDtoMapper.zuDto(anfrage);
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

            return anfrageDtoMapper.zuDto(a);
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
            return anfrageDtoMapper.zuDto(a);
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

    public Anfrage speichere(Anfrage anfrage) {
        return anfrageRepository.save(anfrage);
    }

    public AnfrageResponseDto updateAnfrageKurzbeschreibung(Long id, String kurzbeschreibung) {
        return anfrageRepository.findById(id).map(a -> {
            a.setKurzbeschreibung(kurzbeschreibung);
            anfrageRepository.save(a);
            return anfrageDtoMapper.zuDto(a);
        }).orElse(null);
    }
}
