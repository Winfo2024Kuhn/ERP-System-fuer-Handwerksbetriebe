package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.DokumentFreigabe;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.DokumentFreigabeRepository;
import org.example.kalkulationsprogramm.service.FreigabeArbeitsbeginn;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Glocken-Quelle „Digital angenommen“: Angebote und Auftragsbestätigungen, die der Kunde online
 * angenommen hat. Der Link führt direkt zum Projekt bzw. zur Anfrage, in die das Dokument gehört;
 * geht das nicht, auf die Liste. Läuft in der Transaktion, die {@link BenachrichtigungService} je
 * Quelle öffnet.
 */
@Component
@RequiredArgsConstructor
public class FreigabeBenachrichtigungen {

    private static final int ANZEIGE_LIMIT = 5;
    private static final String ANFRAGEN = "/anfragen";

    private final DokumentFreigabeRepository dokumentFreigabeRepository;
    private final AusgangsGeschaeftsDokumentRepository ausgangsGeschaeftsDokumentRepository;
    private final AnfrageDokumentRepository anfrageDokumentRepository;
    private final AnfrageRepository anfrageRepository;

    /**
     * Digital angenommene Angebote / Auftragsbestätigungen (letzte 30 Tage). Bewusst längeres
     * Fenster als bei E-Mails/Bautagebuch: eine Angebots-Annahme ist ein wichtiges
     * Geschäftsereignis, das man nicht nach einer Woche unsichtbar werden lassen will.
     */
    BenachrichtigungService.Quelle<?> freigaben() {
        List<DokumentFreigabe> akzeptiert = dokumentFreigabeRepository
                .findKuerzlichAkzeptiert(LocalDateTime.now().minusDays(30));
        return BenachrichtigungService.Quelle.von("FREIGABEN_ANGENOMMEN", "Digital angenommen", "FileText",
                "/anfragen?freigabe=accepted", akzeptiert,
                f -> "FREIGABE_ANGENOMMEN:" + f.getId(),
                this::eintrag, ANZEIGE_LIMIT);
    }

    private BenachrichtigungEintragDto eintrag(DokumentFreigabe f) {
        String kunde = f.getKundeName() == null || f.getKundeName().isBlank()
                ? (f.getKundeEmail() == null ? "Kunde" : f.getKundeEmail())
                : f.getKundeName();
        String art = f.getDokumentArt() == null ? "Dokument" : f.getDokumentArt();
        // Ob sofort begonnen werden darf, muss das Büro ohne Klick sehen.
        String beginn = FreigabeArbeitsbeginn.hinweisFuersBuero(f);
        return new BenachrichtigungEintragDto("FREIGABE_ANGENOMMEN:" + f.getId(), "FREIGABE_ANGENOMMEN",
                art + " " + (f.getDokumentNummer() == null ? "" : f.getDokumentNummer()) + " angenommen",
                "Von: " + kunde + (beginn == null ? "" : " · " + beginn),
                f.getAkzeptiertAm() != null ? f.getAkzeptiertAm().toString() : "",
                freigabeZuInstanzLink(f));
    }

    /**
     * Löst aus einer Freigabe den Deep-Link auf die konkrete Anfrage- oder Projekt-Instanz auf.
     * Fallback ist der bisherige Listen-Link, damit der Klick nie ins Leere geht.
     */
    private String freigabeZuInstanzLink(DokumentFreigabe f) {
        if (f == null || f.getQuellTyp() == null) return ANFRAGEN;
        try {
            return switch (f.getQuellTyp()) {
                case AUSGANGS_DOKUMENT -> ausgangsDokumentLink(f.getQuellDokumentId());
                case ANFRAGE -> anfrageDokumentRepository.findById(f.getQuellDokumentId())
                        .filter(d -> d instanceof AnfrageGeschaeftsdokument)
                        .map(d -> (AnfrageGeschaeftsdokument) d)
                        .filter(g -> g.getAnfrage() != null)
                        .map(g -> anfrageOderProjektLink(g.getAnfrage().getId()))
                        .orElse(ANFRAGEN);
                // Projekt-Detail wird nicht über Query-Param geroutet; Liste reicht.
                case PROJEKT -> "/projekte";
            };
        } catch (RuntimeException ignored) {
            return ANFRAGEN;
        }
    }

    private String ausgangsDokumentLink(Long dokumentId) {
        AusgangsGeschaeftsDokument dok = ausgangsGeschaeftsDokumentRepository.findById(dokumentId).orElse(null);
        if (dok == null) return ANFRAGEN;
        // Mit der digitalen Annahme wandelt das System die Anfrage automatisch in ein
        // Projekt um (siehe DokumentFreigabeService). Daher zuerst auf das Projekt prüfen.
        if (dok.getProjekt() != null) {
            return "/projekte?projektId=" + dok.getProjekt().getId();
        }
        if (dok.getAnfrage() != null) {
            return anfrageOderProjektLink(dok.getAnfrage().getId());
        }
        return ANFRAGEN;
    }

    /** Link auf das Projekt, in das die Anfrage umgewandelt wurde, sonst auf die Anfrage. */
    private String anfrageOderProjektLink(Long anfrageId) {
        Long projektId = projektIdAusAnfrage(anfrageId);
        return projektId != null ? "/projekte?projektId=" + projektId : "/anfragen?anfrageId=" + anfrageId;
    }

    /** Projekt, in das eine Anfrage zwischenzeitlich umgewandelt wurde – oder {@code null}. */
    private Long projektIdAusAnfrage(Long anfrageId) {
        if (anfrageId == null) return null;
        try {
            return anfrageRepository.findById(anfrageId)
                    .map(Anfrage::getProjekt)
                    .map(p -> p.getId())
                    .orElse(null);
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
