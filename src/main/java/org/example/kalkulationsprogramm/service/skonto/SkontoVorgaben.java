package org.example.kalkulationsprogramm.service.skonto;

import java.math.BigDecimal;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenSkontoRegel;
import org.example.kalkulationsprogramm.domain.Skonto;
import org.example.kalkulationsprogramm.domain.SkontoModus;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Entscheidet, welches Skonto für einen Kunden und auf einem Dokument gilt, und was daran geändert werden darf
 * (Issue #472). Der Modus kommt aus den Einstellungen ({@link SkontoModus}); ohne Firmendaten ist Skonto aus.
 *
 * <p>Was dem Kunden zugesagt ist ({@link SkontoZusage}), hat Vorrang vor Einstellung und Kunde und läuft von Angebot
 * über Auftragsbestätigung bis in die Rechnung mit.
 *
 * <p>Gebuchte Rechnungen fasst diese Klasse nie an: Sie behalten ihr Skonto, auch wenn es später ausgeschaltet wird.
 */
@Service
@RequiredArgsConstructor
public class SkontoVorgaben {

    static final String AUSGESCHALTET =
            "Skonto ist in den Einstellungen ausgeschaltet. Einschalten kann es nur ein Admin.";
    static final String FUER_ALLE_FESTGELEGT =
            "Das Skonto ist in den Einstellungen für alle Kunden festgelegt. Ändern kann es dort nur ein Admin.";
    static final String REGEL_UNBEKANNT = "Bitte auswählen, welches Skonto für den Kunden gilt.";

    private final FirmeninformationRepository firmeninformationen;
    private final SkontoZusagen zusagen;
    private final KundeRepository kunden;

    /** Was für ein neues Dokument ohne Vorgänger gilt. */
    public record Vorgabe(Skonto skonto, SkontoHerkunft herkunft) {
    }

    private record Einstellung(SkontoModus modus, Skonto skonto) {
    }

    /** @throws ResponseStatusException 404 bei unbekanntem Kunden */
    public Vorgabe fuerKunden(Long id) {
        return kunden.findById(id).map(this::fuer)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Kunde wurde nicht gefunden."));
    }

    /** @param kunde {@code null} = Dokument ohne Kunden, dann zählen die Einstellungen */
    public Vorgabe fuer(Kunde kunde) {
        Einstellung firma = einstellung();
        if (firma.modus() == SkontoModus.AUS) {
            return new Vorgabe(Skonto.KEINES, SkontoHerkunft.EINSTELLUNGEN);
        }
        if (firma.modus() == SkontoModus.FUER_ALLE || kunde == null
                || kunde.getSkontoRegel() == KundenSkontoRegel.STANDARD) {
            return new Vorgabe(firma.skonto(), SkontoHerkunft.EINSTELLUNGEN);
        }
        return new Vorgabe(kunde.getSkontoRegel() == KundenSkontoRegel.EIGENES ? kunde.skonto() : Skonto.KEINES,
                SkontoHerkunft.KUNDE);
    }

    /**
     * Übernimmt das Skonto aus dem Kundenformular. Unveränderte Werte gehen immer durch, damit sich ein Kunde auch
     * bei festgelegtem oder ausgeschaltetem Skonto speichern lässt.
     *
     * @param regel {@code null} = nicht gesendet, der Stand bleibt
     * @throws ResponseStatusException 403, wenn der Modus keine Änderung erlaubt; 400 bei ungültigen Werten
     */
    public void uebernimmAmKunden(Kunde kunde, String regel, BigDecimal prozent, Integer tage) {
        if (regel == null) {
            return;
        }
        KundenSkontoRegel neu = regel(regel);
        Skonto skonto = neu == KundenSkontoRegel.EIGENES ? new Skonto(prozent, tage) : Skonto.KEINES;
        if (neu == kunde.getSkontoRegel() && skonto.equals(kunde.skonto())) {
            return;
        }
        pruefeKundeAenderbar(einstellung().modus());
        if (neu == KundenSkontoRegel.EIGENES) {
            SkontoEingabe.geprueft(prozent, tage);
        }
        kunde.setSkontoRegel(neu);
        kunde.setSkontoProzent(skonto.prozent());
        kunde.setSkontoTage(skonto.tage());
    }

    /**
     * Setzt das Skonto eines neuen Dokuments; Typ, Kunde, Vorgänger und Ersatz-Bezug müssen feststehen. Zuerst das
     * Skonto der stornierten Rechnung, die ersetzt wird, sonst das des Vorgängers, beides auch, wenn es dort keines
     * gibt: Der Kunde bekommt nie ein Skonto, das nicht in seinem Angebot stand. Nur ohne beide zählen Einstellung und
     * Kunde. Was die Anfrage ausdrücklich angibt, gilt danach wie bei {@link #aendere}.
     *
     * @return wie {@link #aendere}
     */
    public Optional<String> setzeFuerNeues(AusgangsGeschaeftsDokument dokument, SkontoWunsch wunsch) {
        if (SkontoAnlass.fuer(dokument.getTyp()) == SkontoAnlass.KEINER) {
            dokument.uebernimmSkonto(Skonto.KEINES);
            return Optional.empty();
        }
        if (dokument.getErsatzFuer() != null) {
            uebernimm(dokument, dokument.getErsatzFuer());
        } else {
            zusagen.vorgaenger(dokument).ifPresentOrElse(vorgaenger -> uebernimmVomVorgaenger(dokument, vorgaenger),
                    () -> dokument.uebernimmSkonto(fuer(dokument.getKunde()).skonto()));
        }
        return aendere(dokument, wunsch);
    }

    /** Ist der Vorgänger storniert, kann weiter vorne mehr zugesagt sein; das wird ohne Rückfrage eingehalten. */
    private void uebernimmVomVorgaenger(AusgangsGeschaeftsDokument dokument, AusgangsGeschaeftsDokument vorgaenger) {
        uebernimm(dokument, vorgaenger);
        zusagen.fuer(dokument).map(SkontoZusage::skonto)
                .filter(zusage -> istUnbestaetigtSchlechter(dokument, dokument.skonto(), zusage))
                .ifPresent(dokument::uebernimmSkonto);
    }

    private void uebernimm(AusgangsGeschaeftsDokument dokument, AusgangsGeschaeftsDokument vorlage) {
        dokument.uebernimmSkonto(zusagen.skonto(vorlage));
        if (vorlage.isSkontoAbweichungBestaetigt()) {
            dokument.bestaetigeSkontoAbweichung(
                    new Skonto(vorlage.getSkontoBestaetigtProzent(), vorlage.getSkontoBestaetigtTage()));
        }
    }

    /**
     * Ändert das Skonto eines Entwurfs. Ist Skonto ausgeschaltet, lässt es sich nur noch abschalten oder auf die
     * Zusage zurückstellen.
     *
     * @return Text fürs Protokoll bei jeder Änderung auf weniger als zugesagt und bei der Rückkehr zur Zusage; sonst
     *         leer
     * @throws ResponseStatusException 400 bei ungültigen Werten, 403 bei ausgeschaltetem Skonto, 409 wenn es ohne
     *                                 Bestätigung schlechter würde als dem Kunden zugesagt
     */
    public Optional<String> aendere(AusgangsGeschaeftsDokument dokument, SkontoWunsch wunsch) {
        if (SkontoAnlass.fuer(dokument.getTyp()) == SkontoAnlass.KEINER) {
            dokument.uebernimmSkonto(Skonto.KEINES);
            return Optional.empty();
        }
        if (!wunsch.istAngegeben()) {
            return Optional.empty();
        }
        Skonto neu = wunsch.skonto();
        SkontoZusage zusage = zusagen.fuer(dokument).orElse(null);
        if (Boolean.TRUE.equals(wunsch.aktiv())) {
            boolean bekannt = neu.equals(dokument.skonto()) || zusage != null && neu.equals(zusage.skonto());
            if (!bekannt && einstellung().modus() == SkontoModus.AUS) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, AUSGESCHALTET);
            }
            neu = SkontoEingabe.geprueft(wunsch.prozent(), wunsch.tage());
        }
        Skonto vorher = dokument.skonto();
        boolean geaendert = !neu.equals(vorher);
        if (zusage != null && istUnbestaetigtSchlechter(dokument, neu, zusage.skonto())) {
            if (!Boolean.TRUE.equals(wunsch.abweichungBestaetigt())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, zusage.meldung());
            }
            dokument.bestaetigeSkontoAbweichung(neu);
            geaendert = true;
        }
        uebernimmGegenZusage(dokument, neu, zusage);
        return geaendert && zusage != null ? zusage.protokoll(vorher, neu) : Optional.empty();
    }

    /** Hält das Dokument die Zusage ein, erlischt eine frühere Bestätigung, weniger zu geben. */
    private static void uebernimmGegenZusage(AusgangsGeschaeftsDokument dokument, Skonto neu, SkontoZusage zusage) {
        dokument.uebernimmSkonto(neu);
        if (zusage != null && !neu.istSchlechterAls(zusage.skonto())) {
            dokument.verwirfSkontoAbweichung();
        }
    }

    /**
     * Setzt das Skonto beim Zurückholen eines älteren Stands; der übrige Inhalt lässt sich immer zurückholen. Ist Skonto
     * ausgeschaltet, kommt keines zurück, das der Entwurf nicht ohnehin trägt. Würde der Stand eine Zusage an den
     * Kunden brechen, bleibt das Skonto des Entwurfs.
     */
    public void uebernimmAusStand(AusgangsGeschaeftsDokument dokument, Skonto imStand) {
        SkontoZusage zusage = zusagen.fuer(dokument).orElse(null);
        uebernimmGegenZusage(dokument, ausStand(dokument, imStand, zusage), zusage);
    }

    private Skonto ausStand(AusgangsGeschaeftsDokument dokument, Skonto imStand, SkontoZusage zusage) {
        if (imStand.equals(dokument.skonto())) {
            return imStand;
        }
        Skonto neu = einstellung().modus() == SkontoModus.AUS ? Skonto.KEINES : imStand;
        boolean brichtZusage = zusage != null && istUnbestaetigtSchlechter(dokument, neu, zusage.skonto());
        return brichtZusage ? dokument.skonto() : neu;
    }

    /** Was dem Kunden in diesem Vorgang schon zugesagt ist; fragt nach, deshalb nicht für Listen. */
    public Optional<SkontoZusage> zusage(AusgangsGeschaeftsDokument dokument) {
        return zusagen.fuer(dokument);
    }

    private static boolean istUnbestaetigtSchlechter(AusgangsGeschaeftsDokument dokument, Skonto neu, Skonto zusage) {
        return neu.istSchlechterAls(zusage) && !dokument.istSkontoAbweichungBestaetigt(neu);
    }

    private Einstellung einstellung() {
        return firmeninformationen.findFirmeninformation()
                .map(f -> new Einstellung(f.getSkontoModus(), f.skonto()))
                .orElse(new Einstellung(SkontoModus.AUS, Skonto.KEINES));
    }

    private static void pruefeKundeAenderbar(SkontoModus modus) {
        if (modus != SkontoModus.JE_KUNDE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    modus == SkontoModus.AUS ? AUSGESCHALTET : FUER_ALLE_FESTGELEGT);
        }
    }

    private static KundenSkontoRegel regel(String text) {
        for (KundenSkontoRegel regel : KundenSkontoRegel.values()) {
            if (regel.name().equals(text)) {
                return regel;
            }
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, REGEL_UNBEKANNT);
    }
}
