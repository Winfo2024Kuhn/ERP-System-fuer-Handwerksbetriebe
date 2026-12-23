package org.example.kalkulationsprogramm.service.steuer;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.SperrbarerTyp;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentResponseDto;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.DatensatzLockService;
import org.example.kalkulationsprogramm.service.dokumentstand.DokumentStandService;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Stellt ein noch änderbares Ausgangsdokument auf die Umsatzsteuer der gestellten Rechnung im
 * Vorgang bzw. der Firmeneinstellung um oder schaltet die Bauleistung nach § 13b UStG ein und aus.
 * Der Nettobetrag bleibt, der Bruttobetrag und die Preise von Projekt und Anfrage werden neu
 * gerechnet; die Änderung steht mit Bearbeiter im GoBD-Verlauf. Ist die Steuerart schon die
 * gewünschte, passiert nichts.
 */
@Service
@RequiredArgsConstructor
public class SteuerartUmstellungService {

    static final String NICHT_GEFUNDEN = "Dokument nicht gefunden.";
    static final String KEINE_SPERRE = "Dokument wird gerade von einem anderen Benutzer bearbeitet.";
    static final String UNGUELTIG = "Bitte eine gültige Art der Umsatzsteuer angeben.";
    static final String PASST_NICHT = "Diese Art der Umsatzsteuer passt nicht zur Einstellung unter Firma.";
    static final String GESPERRT =
            "Dieses Dokument ist schon verschickt oder gebucht und lässt sich nicht mehr umstellen.";
    static final String VOM_ORIGINAL =
            "Dieses Dokument übernimmt die Umsatzsteuer der ursprünglichen Rechnung und lässt sich nicht umstellen.";

    private final AusgangsGeschaeftsDokumentRepository dokumentRepository;
    private final FrontendUserProfileRepository benutzerRepository;
    private final SteuerartErmittlung ermittlung;
    private final DatensatzLockService lockService;
    private final AusgangsGeschaeftsDokumentAuditService auditService;
    private final ProjektpreisService projektpreisService;
    private final DokumentStandService standService;
    private final AusgangsGeschaeftsDokumentService dokumentService;

    @Transactional
    public AusgangsGeschaeftsDokumentResponseDto stelleUm(Long id, String wunsch, Long benutzerId, String ip) {
        AusgangsGeschaeftsDokument dokument = dokumentRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, NICHT_GEFUNDEN));
        if (!lockService.isHeldBy(SperrbarerTyp.AUSGANG, id, benutzerId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, KEINE_SPERRE);
        }
        Steuerart ziel = pruefe(dokument, wunsch);
        if (dokument.getSteuerart() != ziel) {
            wendeAn(dokument, ziel, benutzerId, ip);
        }
        return dokumentService.findById(id);
    }

    private Steuerart pruefe(AusgangsGeschaeftsDokument dokument, String wunsch) {
        Steuerart ziel = Steuerart.ausText(wunsch).orElseThrow(() -> ungueltig(UNGUELTIG));
        if (!ermittlung.istErlaubtesZiel(dokument, ziel)) {
            throw ungueltig(PASST_NICHT);
        }
        if (!SteuerartErmittlung.istUmstellbar(dokument)) {
            throw ungueltig(GESPERRT);
        }
        if (SteuerartErmittlung.istSteuerFest(dokument)) {
            throw ungueltig(VOM_ORIGINAL);
        }
        String sperrgrund = ermittlung.sperrgrund(dokument, ziel);
        if (sperrgrund != null) {
            throw ungueltig(sperrgrund);
        }
        return ziel;
    }

    private void wendeAn(AusgangsGeschaeftsDokument dokument, Steuerart ziel, Long benutzerId, String ip) {
        DokumentSteuer vorher = DokumentSteuer.aus(dokument);
        dokument.wendeSteuerartAn(ziel);
        BigDecimal netto = dokument.getBetragNetto();
        if (netto != null) {
            dokument.setBetragBrutto(SteuerRechnung.brutto(netto, dokument.getMwstSatz()));
        }
        AusgangsGeschaeftsDokument gespeichert = dokumentRepository.save(dokument);
        auditService.protokolliereAenderung(gespeichert, benutzerRepository.findById(benutzerId).orElse(null),
                "Umsatzsteuer umgestellt: " + bezeichnung(vorher) + " → " + bezeichnung(DokumentSteuer.aus(dokument)), ip);
        standService.merkeBearbeitung(gespeichert.getId(), benutzerId);
        if (gespeichert.getProjekt() != null) {
            projektpreisService.aktualisiereProjektPreisAusDokumenten(gespeichert.getProjekt().getId());
        }
        if (gespeichert.getAnfrage() != null) {
            projektpreisService.aktualisiereAnfragePreisAusDokumenten(gespeichert.getAnfrage().getId());
        }
    }

    private static String bezeichnung(DokumentSteuer steuer) {
        return steuer.steuerart().bezeichnung(steuer.prozentText() + " %");
    }

    private static ResponseStatusException ungueltig(String meldung) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, meldung);
    }
}
