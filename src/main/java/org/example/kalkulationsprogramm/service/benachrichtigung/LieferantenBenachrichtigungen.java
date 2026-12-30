package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantReklamationRepository;
import org.example.kalkulationsprogramm.repository.WareneingangKontrolleRepository;
import org.example.kalkulationsprogramm.repository.WareneingangKontrolleRepository.ReklamationLieferung;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Die Lieferanten-Quellen der Glocke: neue Lieferscheine und offene Reklamationen, beide meist
 * von Mitarbeitern per Handy-App erfasst. Jeder Eintrag führt zum Lieferanten (Reiter Dokumente
 * bzw. Reklamationen), eine Reklamation aus einer Wareneingangskontrolle direkt zur Lieferung.
 * Läuft in der Transaktion, die {@link BenachrichtigungService} je Quelle öffnet.
 */
@Component
@RequiredArgsConstructor
public class LieferantenBenachrichtigungen {

    private static final int ANZEIGE_LIMIT = 3;
    private static final int BESCHREIBUNG_MAX = 60;

    private final LieferantDokumentRepository lieferantDokumentRepository;
    private final LieferantReklamationRepository lieferantReklamationRepository;
    private final WareneingangKontrolleRepository kontrollen;

    /** Neue Lieferscheine (letzte 48 Stunden – von Mitarbeitern per Mobil-App hochgeladen). */
    BenachrichtigungService.Quelle<?> lieferscheine() {
        List<LieferantDokument> neue = lieferantDokumentRepository
                .findRecentLieferscheine(LocalDateTime.now().minusHours(48));
        return BenachrichtigungService.Quelle.von("LIEFERSCHEINE", "Neue Lieferscheine", "Truck", "/lieferanten",
                neue, d -> "LIEFERSCHEIN:" + d.getId(), LieferantenBenachrichtigungen::lieferscheinEintrag,
                ANZEIGE_LIMIT);
    }

    /** Offene Reklamationen (von Mitarbeitern per Mobil-App erfasst). */
    BenachrichtigungService.Quelle<?> reklamationen() {
        List<LieferantReklamation> offen = lieferantReklamationRepository
                .findByStatusOrderByErstelltAmDesc(ReklamationStatus.OFFEN);
        Map<Long, Long> lieferungen = lieferungen(offen);
        return BenachrichtigungService.Quelle.von("REKLAMATIONEN", "Offene Reklamationen", "AlertTriangle",
                "/lieferanten", offen, r -> "REKLAMATION:" + r.getId(),
                r -> reklamationEintrag(r, lieferungen.get(r.getId())), ANZEIGE_LIMIT);
    }

    /** Eine Abfrage für alle: Reklamation → Lieferung, an der sie bei der Kontrolle entstand. */
    private Map<Long, Long> lieferungen(List<LieferantReklamation> reklamationen) {
        if (reklamationen.isEmpty()) {
            return Map.of();
        }
        return kontrollen.findeLieferungen(reklamationen.stream().map(LieferantReklamation::getId).toList()).stream()
                .collect(Collectors.toMap(ReklamationLieferung::getReklamationId, ReklamationLieferung::getLieferungId,
                        (a, b) -> a));
    }

    private static BenachrichtigungEintragDto lieferscheinEintrag(LieferantDokument d) {
        String lieferantName = "";
        Long lieferantId = null;
        String dokumentNr = "";
        String uploader = "";
        try {
            if (d.getLieferant() != null) {
                lieferantName = d.getLieferant().getLieferantenname();
                lieferantId = d.getLieferant().getId();
            }
            if (d.getGeschaeftsdaten() != null && d.getGeschaeftsdaten().getDokumentNummer() != null) {
                dokumentNr = d.getGeschaeftsdaten().getDokumentNummer();
            }
            if (d.getUploadedBy() != null) {
                uploader = d.getUploadedBy().getVorname() + " " + d.getUploadedBy().getNachname();
            }
        } catch (RuntimeException e) {
            /* lazy loading */
        }
        String titel = !dokumentNr.isBlank() ? dokumentNr
                : d.getEffektiverDateiname() != null ? d.getEffektiverDateiname() : "Lieferschein";
        return new BenachrichtigungEintragDto("LIEFERSCHEIN:" + d.getId(), "LIEFERSCHEIN", titel,
                lieferantName + (uploader.isBlank() ? "" : " – von " + uploader),
                d.getUploadDatum() != null ? d.getUploadDatum().toString() : "",
                lieferantId != null ? "/lieferanten?lieferantId=" + lieferantId + "&tab=dokumente" : "/lieferanten");
    }

    private static BenachrichtigungEintragDto reklamationEintrag(LieferantReklamation r, Long lieferungId) {
        String lieferantName = "";
        Long lieferantId = null;
        try {
            if (r.getLieferant() != null) {
                lieferantName = r.getLieferant().getLieferantenname();
                lieferantId = r.getLieferant().getId();
            }
        } catch (RuntimeException e) {
            /* lazy loading */
        }
        String beschreibung = r.getBeschreibung() != null && !r.getBeschreibung().isBlank()
                ? (r.getBeschreibung().length() > BESCHREIBUNG_MAX
                        ? r.getBeschreibung().substring(0, BESCHREIBUNG_MAX) + "…"
                        : r.getBeschreibung())
                : "Keine Beschreibung";
        return new BenachrichtigungEintragDto("REKLAMATION:" + r.getId(), "REKLAMATION",
                "Reklamation: " + lieferantName, beschreibung,
                r.getErstelltAm() != null ? r.getErstelltAm().toString() : "",
                reklamationLink(lieferantId, lieferungId));
    }

    private static String reklamationLink(Long lieferantId, Long lieferungId) {
        if (lieferungId != null) {
            return "/bestellungen?tab=wareneingang&lieferung=" + lieferungId;
        }
        return lieferantId != null ? "/lieferanten?lieferantId=" + lieferantId + "&tab=reklamationen" : "/lieferanten";
    }
}
