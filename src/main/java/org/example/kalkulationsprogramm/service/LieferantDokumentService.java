package org.example.kalkulationsprogramm.service;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.AbteilungDokumentBerechtigungRepository;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungLinks;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangSchutz;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class LieferantDokumentService {

        private final LieferantDokumentRepository dokumentRepository;
        private final AbteilungDokumentBerechtigungRepository berechtigungRepository;
        private final MitarbeiterRepository mitarbeiterRepository;
        private final LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
        private final EmailAttachmentRepository emailAttachmentRepository;
        private final LieferantDateiablage dateiablage;
        private final WareneingangSchutz wareneingang;

        /**
         * Ermittelt die sichtbaren und scanbaren Dokumenttypen für einen Mitarbeiter
         * basierend auf seinen Abteilungszugehörigkeiten.
         */
        @Transactional(readOnly = true)
        public LieferantDokumentDto.BerechtigungenResponse getBerechtigungen(Long mitarbeiterId) {
                Mitarbeiter mitarbeiter = mitarbeiterRepository.findById(mitarbeiterId)
                                .orElseThrow(() -> new RuntimeException("Mitarbeiter nicht gefunden"));

                List<Long> abteilungIds = mitarbeiter.getAbteilungen().stream()
                                .map(Abteilung::getId)
                                .collect(Collectors.toList());

                if (abteilungIds.isEmpty()) {
                        return LieferantDokumentDto.BerechtigungenResponse.builder()
                                        .sichtbareTypen(List.of())
                                        .scanbarTypen(List.of())
                                        .build();
                }

                List<LieferantDokumentTyp> sichtbar = berechtigungRepository
                                .findSichtbareTypenByAbteilungIds(abteilungIds)
                                .stream()
                                .map(this::safeValueOf)
                                .filter(Objects::nonNull)
                                .distinct()
                                .collect(Collectors.toList());

                List<LieferantDokumentTyp> scanbar = berechtigungRepository
                                .findScanbarTypenByAbteilungIds(abteilungIds)
                                .stream()
                                .map(this::safeValueOf)
                                .filter(Objects::nonNull)
                                .distinct()
                                .collect(Collectors.toList());

                return LieferantDokumentDto.BerechtigungenResponse.builder()
                                .sichtbareTypen(sichtbar)
                                .scanbarTypen(scanbar)
                                .build();
        }

        private LieferantDokumentTyp safeValueOf(String typeName) {
                if (typeName == null)
                        return null;
                // Legacy-Mapping
                if ("EINGANGSRECHNUNG".equalsIgnoreCase(typeName)) {
                        return LieferantDokumentTyp.RECHNUNG;
                }
                try {
                        return LieferantDokumentTyp.valueOf(typeName);
                } catch (IllegalArgumentException e) {
                        return null;
                }
        }

        /**
         * Lädt Dokumente eines Lieferanten, beschränkt auf die übergebenen sichtbaren
         * Dokumenttypen (siehe {@code LieferantDokumentZugriffService}).
         */
        @Transactional(readOnly = true)
        public List<LieferantDokumentDto.Response> getDokumenteFiltered(Long lieferantId,
                        Set<LieferantDokumentTyp> sichtbareTypen, LieferantDokumentTyp typFilter) {
                if (sichtbareTypen.isEmpty()) {
                        return List.of();
                }

                List<LieferantDokument> dokumente;
                if (typFilter != null) {
                        if (!sichtbareTypen.contains(typFilter)) {
                                return List.of();
                        }
                        dokumente = dokumentRepository.findByLieferantIdAndTypOrderByUploadDatumDesc(lieferantId,
                                        typFilter);
                } else {
                        dokumente = dokumentRepository.findByLieferantIdAndTypIn(lieferantId,
                                        List.copyOf(sichtbareTypen));
                }

                return dokumente.stream().map(this::toDto).collect(Collectors.toList());
        }

        /**
         * Findet ein Dokument anhand der ID.
         */
        @Transactional(readOnly = true)
        public LieferantDokument findById(Long dokumentId) {
                return dokumentRepository.findById(dokumentId).orElse(null);
        }

        /**
         * Findet ein Dokument anhand der ID und gibt das DTO zurück.
         */
        @Transactional(readOnly = true)
        public LieferantDokumentDto.Response getDokumentById(Long dokumentId) {
                var dok = dokumentRepository.findById(dokumentId).orElse(null);
                if (dok == null) {
                        return null;
                }
                return toDto(dok);
        }

        @Transactional(readOnly = true)
        public long zaehleDokumente(Long lieferantId) {
                return dokumentRepository.zaehleByLieferantId(lieferantId);
        }

        /**
         * Welche der E-Mail-Anhänge sind als Lieferanten-Dokument eines der übergebenen Typen
         * abgelegt? Dient dazu, Anhänge nicht sichtbarer Dokumenttypen auszublenden.
         */
        @Transactional(readOnly = true)
        public Set<Long> findAnhangIdsMitTyp(Collection<Long> anhangIds, Set<LieferantDokumentTyp> typen) {
                if (anhangIds.isEmpty() || typen.isEmpty()) {
                        return Set.of();
                }
                return new HashSet<>(dokumentRepository.findAnhangIdsMitDokumentTyp(anhangIds, typen));
        }

        /** Zählt nur Dokumente der übergebenen (sichtbaren) Typen. */
        @Transactional(readOnly = true)
        public long zaehleDokumente(Long lieferantId, Set<LieferantDokumentTyp> sichtbareTypen) {
                if (sichtbareTypen.isEmpty()) {
                        return 0;
                }
                return dokumentRepository.zaehleByLieferantIdAndTypIn(lieferantId, List.copyOf(sichtbareTypen));
        }

        /**
         * Interner Loader für alle Dokumente eines Lieferanten (ohne Berechtigungsfilter).
         * Vor der Auslieferung muss der Zugriffservice die Antwort auf sichtbare Typen begrenzen.
         */
        @Transactional(readOnly = true)
        public List<LieferantDokumentDto.Response> getDokumenteByLieferant(Long lieferantId,
                        LieferantDokumentTyp typFilter) {
                List<LieferantDokument> dokumente;
                if (typFilter != null) {
                        dokumente = dokumentRepository.findByLieferantIdAndTypOrderByUploadDatumDesc(lieferantId,
                                        typFilter);
                } else {
                        dokumente = dokumentRepository.findByLieferantIdOrderByUploadDatumDesc(lieferantId);
                }
                return dokumente.stream().map(this::toDto).collect(Collectors.toList());
        }

        /**
         * Fügt Verknüpfungen zu einem Dokument hinzu.
         */
        @Transactional
        public LieferantDokumentDto.Response addVerknuepfungen(Long dokumentId, Set<Long> verknuepfteIds) {
                LieferantDokument dokument = dokumentRepository.findById(dokumentId)
                                .orElseThrow(() -> new RuntimeException("Dokument nicht gefunden"));

                Set<LieferantDokument> neueVerknuepfungen = new HashSet<>(
                                dokumentRepository.findAllById(verknuepfteIds));
                dokument.getVerknuepfteDokumente().addAll(neueVerknuepfungen);

                dokument = dokumentRepository.save(dokument);
                return toDto(dokument);
        }

        private LieferantDokumentDto.Response toDto(LieferantDokument dok) {
                // URL konstruieren aus Attachment-Referenz
                String url = null;
                if (dok.getAttachment() != null && dok.getAttachment().getEmail() != null) {
                        // Dokument aus Email-Attachment - verwende den UnifiedEmailController Endpunkt
                        Long emailId = dok.getAttachment().getEmail().getId();
                        Long attachmentId = dok.getAttachment().getId();
                        url = "/api/emails/" + emailId + "/attachments/" + attachmentId;
                } else if (dok.getGespeicherterDateiname() != null) {
                        // Manuell hochgeladenes Dokument oder Vendor-Invoice
                        url = "/api/lieferanten/" + dok.getLieferant().getId() + "/dokumente/" + dok.getId()
                                        + "/download";
                }

                LieferantDokumentDto.Response.ResponseBuilder builder = LieferantDokumentDto.Response.builder()
                                .id(dok.getId())
                                .lieferantId(dok.getLieferant().getId())
                                .lieferantName(dok.getLieferant().getLieferantenname())
                                .typ(dok.getTyp())
                                .originalDateiname(dok.getEffektiverDateiname())
                                .gespeicherterDateiname(dok.getEffektiverGespeicherterDateiname())
                                .hatDatei(dok.hatDatei())
                                .uploadDatum(dok.getUploadDatum())
                                .url(url)
                                .ausgeblendet(dok.isAusgeblendet())
                                .originalXmlUrl(ERechnungLinks.originalXmlUrl(dok))
                                .lesefassung(dok.isLesefassung())
                                .uploadedByName(dok.getUploadedBy() != null
                                                ? dok.getUploadedBy().getVorname() + " "
                                                                + dok.getUploadedBy().getNachname()
                                                : null)

                                .projektAnteile(dok.getProjektAnteile().stream()
                                                .filter(pa -> pa.getProjekt() != null || pa.getKostenstelle() != null)
                                                .map(pa -> {
                                                        LieferantDokumentDto.ProjektAnteilRef.ProjektAnteilRefBuilder b =
                                                                LieferantDokumentDto.ProjektAnteilRef.builder()
                                                                        .id(pa.getId())
                                                                        .prozent(pa.getProzent())
                                                                        .berechneterBetrag(pa.getWirksamerBetrag())
                                                                        .beschreibung(pa.getBeschreibung())
                                                                        .zugeordnetAm(pa.getZugeordnetAm());
                                                        if (pa.getZugeordnetVon() != null) {
                                                                b.zugeordnetVonName(pa.getZugeordnetVon().getDisplayName());
                                                        }
                                                        if (pa.getProjekt() != null) {
                                                                b.projektId(pa.getProjekt().getId())
                                                                 .projektName(pa.getProjekt().getBauvorhaben())
                                                                 .auftragsnummer(pa.getProjekt().getAuftragsnummer());
                                                        }
                                                        if (pa.getKostenstelle() != null) {
                                                                b.kostenstelleId(pa.getKostenstelle().getId())
                                                                 .kostenstelleName(pa.getKostenstelle().getBezeichnung());
                                                        }
                                                        return b.build();
                                                })
                                                .collect(Collectors.toList()))
                                .verknuepfteDokumente(dok.getVerknuepfteDokumente().stream()
                                                .map(v -> LieferantDokumentDto.VerknuepftesDoc.builder()
                                                                .id(v.getId())
                                                                .typ(v.getTyp())
                                                                .originalDateiname(v.getEffektiverDateiname())
                                                                .uploadDatum(v.getUploadDatum())
                                                                .build())
                                                .collect(Collectors.toList()));

                // Geschäftsdaten hinzufügen falls vorhanden
                if (dok.getGeschaeftsdaten() != null) {
                        LieferantGeschaeftsdokument gd = dok.getGeschaeftsdaten();
                        builder.geschaeftsdaten(LieferantDokumentDto.GeschaeftsdatenRef.builder()
                                        .dokumentNummer(gd.getDokumentNummer())
                                        .dokumentDatum(gd.getDokumentDatum())
                                        .betragNetto(gd.getBetragNetto())
                                        .betragBrutto(gd.getBetragBrutto())
                                        .liefertermin(gd.getLiefertermin())
                                        .bestellnummer(gd.getBestellnummer())
                                        .referenzNummer(gd.getReferenzNummer())
                                        .aiConfidence(gd.getAiConfidence())
                                        // Zahlungsstatus
                                        .zahlungsziel(gd.getZahlungsziel())
                                        .bezahlt(gd.getBezahlt())
                                        .bezahltAm(gd.getBezahltAm())
                                        .bereitsGezahlt(gd.getBereitsGezahlt())
                                        .zahlungsart(gd.getZahlungsart())
                                        // Skonto-Konditionen
                                        .skontoTage(gd.getSkontoTage())
                                        .skontoProzent(gd.getSkontoProzent())
                                        .nettoTage(gd.getNettoTage())
                                        .tatsaechlichGezahlt(gd.getTatsaechlichGezahlt())
                                        .mitSkonto(gd.getMitSkonto())
                                        // Neu: Flag für manuelle Prüfung
                                        .manuellePruefungErforderlich(gd.getManuellePruefungErforderlich())
                                        .datenquelle(gd.getDatenquelle())
                                        .build());
                }

                return builder.build();
        }

        /**
         * Löscht ein Lieferantendokument physisch. RECHNUNG und GUTSCHRIFT sind
         * aus GoBD-Gründen gesperrt — zuerst Typ auf SONSTIG ändern.
         *
         * @throws jakarta.persistence.EntityNotFoundException wenn das Dokument nicht existiert
         * @throws IllegalArgumentException wenn der Dokumenttyp GoBD-geschützt oder die Lieferung schon kontrolliert ist
         */
        @Transactional
        public void loescheDokument(Long id, String adminUsername) {
                LieferantDokument dokument = dokumentRepository.findById(id)
                        .orElseThrow(() -> new jakarta.persistence.EntityNotFoundException("Dokument nicht gefunden: " + id));

                if (LieferantDokumentTyp.RECHNUNG == dokument.getTyp()
                        || LieferantDokumentTyp.GUTSCHRIFT == dokument.getTyp()) {
                        String art = LieferantDokumentTyp.RECHNUNG == dokument.getTyp() ? "Rechnung" : "Gutschrift";
                        throw new IllegalArgumentException(
                                "Eine " + art + " muss aufbewahrt werden und kann deshalb nicht gelöscht werden. "
                                + "Ist das Dokument gar keine " + art + ", bitte zuerst die Art auf „Sonstiges“ ändern.");
                }

                if (wareneingang.istKontrolliert(dokument)) {
                        throw new IllegalArgumentException("Diese Lieferung wurde am Handy schon kontrolliert, der "
                                + "Lieferschein kann deshalb nicht gelöscht werden. Du kannst ihn stattdessen ausblenden.");
                }

                log.info("Admin '{}' löscht Lieferantendokument ID={}", adminUsername, id);

                // EmailAttachment entkoppeln – aiProcessed NICHT auf false setzen,
                // damit der nächste Verarbeitungslauf das Dokument nicht neu anlegt.
                emailAttachmentRepository.findByLieferantDokumentId(id).forEach(att -> {
                        att.setLieferantDokument(null);
                        emailAttachmentRepository.save(att);
                });

                // Physische Datei nur löschen, wenn sie exklusiv diesem Dokument gehört
                // (manueller Upload). Bei Email-Attachment oder mobilem Beleg liegt die
                // Datei im jeweils anderen Modul und wird dort weiter benötigt.
                if (dokument.getAttachment() == null && dokument.getBeleg() == null
                                && dokument.getGespeicherterDateiname() != null
                                && dokument.getLieferant() != null) {
                        dateiablage.loescheDokument(dokument.getLieferant().getId(),
                                        dokument.getGespeicherterDateiname());
                }
                // Von Hand hochgeladene Original-XML liegt im selben Ordner und geht mit; die XML aus
                // einer Mail liegt im Mail-Anhang-Ordner und bleibt dort (loescheDokument findet sie nicht).
                if (dokument.getOriginalXmlDateiname() != null && dokument.getLieferant() != null) {
                        dateiablage.loescheDokument(dokument.getLieferant().getId(),
                                        dokument.getOriginalXmlDateiname());
                }

                // Kettenverknüpfungen lösen
                dokument.getVerknuepfteDokumente().clear();
                dokument.getVerknuepftVon().forEach(vd -> vd.getVerknuepfteDokumente().remove(dokument));
                dokument.getProjektAnteile().clear();
                dokument.setAttachment(null);
                dokumentRepository.saveAndFlush(dokument);

                dokumentRepository.delete(dokument);
        }
}
