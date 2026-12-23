package org.example.kalkulationsprogramm.service.stornoneuauflage;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentErstellenDto;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.dokumentbetrag.DokumentBetrag;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.example.kalkulationsprogramm.service.steuer.SteuerRechnung;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * „Neue Rechnung aus Storno“: Aus einer stornierten Rechnung entsteht mit einem Klick ein
 * bearbeitbarer Entwurf mit denselben Inhalten (Positionen, Texte samt Textbausteinen, Betreff,
 * Betrag, Steuersatz, Zahlungsziel, Rechnungsanschrift, Kunde, Projekt, Anfrage).
 *
 * <p>Der Entwurf entsteht über {@link AusgangsGeschaeftsDokumentService#erstellen}, damit alle
 * Regeln des normalen Anlegens gelten (neue Nummer, Datum heute, Vorgang abgeschlossen,
 * Abrechnungsbasis, gesperrter Kunde, Audit). Er hängt am Vorgänger der stornierten Rechnung
 * (AB/Angebot), damit die Kette bleibt; eine eigenständige Rechnung ohne Vorgänger bekommt auch einen
 * Ersatz ohne Vorgänger. Statt der stornierten Rechnung darf auch ihre Stornorechnung übergeben werden.</p>
 *
 * <p>Geprüft wird wie beim Anlegen über den Dialog „Rechnung erstellen“, damit ein Ersatz immer geht,
 * wenn das Original ging: Teil- und Abschlagsrechnung mit ihrem Betrag gegen den Restbetrag (die
 * stornierte zählt dort nicht mehr), die Schlussrechnung mit dem aktuellen Restbetrag, die einfache
 * Rechnung ohne Betrag (also ohne Restbetrags-Prüfung); ihr Betrag und ihre Positionen kommen danach
 * unverändert dazu. Eine Abschlagsrechnung behält ihre Abschlagsnummer; die stornierte mit Ersatz
 * zählt bei der Nummer des nächsten neuen Abschlags nicht mehr mit
 * ({@code AusgangsGeschaeftsDokumentRepository#countByVorgaengerIdAndTyp}).</p>
 *
 * <p><b>Zwei Einträge im Prüfprotokoll:</b> {@code erstellen} schreibt „Initiale Erstellung“ (ERSTELLT)
 * mit dem Zwischenstand, den es selbst anlegt (z. B. vorläufige Abschlagsnummer, bei der einfachen
 * Rechnung noch ohne Betrag und mit den Positionen der AB). Danach übernimmt {@code uebernimmInhalt} den
 * endgültigen Inhalt der stornierten Rechnung; dieser Stand steht im zweiten Eintrag (GEAENDERT) mit
 * dem Grund „Neu angelegt als Ersatz für &lt;Nummer&gt;“. So hält die Hash-Kette beide Stände fest.</p>
 *
 * <p>Je stornierter Rechnung gibt es höchstens einen Ersatz ({@code ersatz_fuer_id}, eindeutiger
 * Index). Wird der Ersatz-Entwurf gelöscht, ist der Platz wieder frei; wird er selbst storniert,
 * dient er wieder als Vorlage (eigene Kette).</p>
 */
@Service
@RequiredArgsConstructor
public class StornoNeuauflageService {

    static final String NICHT_GEFUNDEN = "Die Rechnung wurde nicht gefunden.";
    static final String FALSCHER_TYP =
            "Nur Rechnungen lassen sich so neu anlegen. Gutschriften und Stornorechnungen nicht.";
    static final String NICHT_STORNIERT =
            "Nur stornierte Rechnungen lassen sich als Vorlage für eine neue Rechnung nutzen.";
    static final String GLEICHZEITIG_ANGELEGT =
            "Zu dieser Rechnung wurde gerade schon eine neue Rechnung angelegt. Bitte die Liste neu laden und diese öffnen.";

    private static final Set<AusgangsGeschaeftsDokumentTyp> RECHNUNGSTYPEN = EnumSet.of(
            AusgangsGeschaeftsDokumentTyp.RECHNUNG,
            AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG,
            AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG,
            AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG);

    private final AusgangsGeschaeftsDokumentService dokumentService;
    private final ProjektpreisService projektpreisService;
    private final AusgangsGeschaeftsDokumentRepository dokumentRepository;
    private final AusgangsGeschaeftsDokumentAuditService auditService;
    private final FrontendUserProfileRepository benutzerRepository;

    /**
     * Legt den Ersatz-Entwurf für die stornierte Rechnung {@code id} an. Ist {@code id} eine
     * Stornorechnung, gilt ihr Vorgänger (die stornierte Rechnung) als Vorlage.
     *
     * @param bearbeiterId angemeldeter Benutzer (aus der Anmeldung, nie vom Client)
     * @throws ResponseStatusException 404 (unbekannt), 400 (kein Rechnungstyp, nicht storniert,
     *                                 Regel aus {@code erstellen}), 409 (schon ersetzt; gesperrter Kunde)
     */
    @Transactional
    public AusgangsGeschaeftsDokument neuAusStorno(Long id, Long bearbeiterId, String ipAdresse) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, NICHT_GEFUNDEN);
        }
        // Erst sperren, dann prüfen: Ein Doppelklick wartet hier und sieht danach den ersten Ersatz.
        AusgangsGeschaeftsDokument original = vorlage(id);
        pruefeVorlage(original);

        boolean ohneBetragspruefung = istEinfacheRechnungAmVorgang(original);
        AusgangsGeschaeftsDokument neu = erstelle(entwurfAus(original, ohneBetragspruefung), original, bearbeiterId,
                ipAdresse);
        uebernimmInhalt(neu, original);
        if (ohneBetragspruefung) {
            aktualisierePreise(neu);
        }
        auditService.protokolliereAenderung(neu,
                bearbeiterId != null ? benutzerRepository.findById(bearbeiterId).orElse(null) : null,
                "Neu angelegt als Ersatz für " + original.getDokumentNummer(), ipAdresse);
        return neu;
    }

    /** Die stornierte Rechnung (gesperrt); bei einer Stornorechnung deren Vorgänger. */
    private AusgangsGeschaeftsDokument vorlage(Long id) {
        AusgangsGeschaeftsDokument dokument = sperre(id);
        if (dokument.getTyp() != AusgangsGeschaeftsDokumentTyp.STORNO) {
            return dokument;
        }
        if (dokument.getVorgaenger() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, NICHT_GEFUNDEN);
        }
        return sperre(dokument.getVorgaenger().getId());
    }

    private AusgangsGeschaeftsDokument sperre(Long id) {
        return dokumentRepository.sperreZumErsetzen(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, NICHT_GEFUNDEN));
    }

    /**
     * Eine einfache Rechnung legt der Dialog ohne Betrag und ohne eigene Positionen an (keine
     * Restbetrags-Prüfung). Ohne Vorgänger gibt es ohnehin keine Prüfung.
     */
    private static boolean istEinfacheRechnungAmVorgang(AusgangsGeschaeftsDokument original) {
        return original.getTyp() == AusgangsGeschaeftsDokumentTyp.RECHNUNG && original.getVorgaenger() != null;
    }

    private void pruefeVorlage(AusgangsGeschaeftsDokument original) {
        if (!RECHNUNGSTYPEN.contains(original.getTyp())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, FALSCHER_TYP);
        }
        if (!original.isStorniert()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, NICHT_STORNIERT);
        }
        dokumentRepository.findFirstByErsatzFuerId(original.getId()).ifPresent(ersatz -> {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Zu dieser Rechnung gibt es schon die neue Rechnung "
                    + ersatz.getDokumentNummer() + ". Bitte diese öffnen.");
        });
    }

    /** Inhalte der stornierten Rechnung; Nummer, Datum und Status vergibt {@code erstellen} neu. */
    private AusgangsGeschaeftsDokumentErstellenDto entwurfAus(AusgangsGeschaeftsDokument original,
            boolean ohneBetragspruefung) {
        AusgangsGeschaeftsDokumentErstellenDto dto = new AusgangsGeschaeftsDokumentErstellenDto();
        dto.setTyp(original.getTyp());
        dto.setBetreff(original.getBetreff());
        dto.setBetragNetto(ohneBetragspruefung ? null : betragFuerPruefung(original));
        dto.setZahlungszielTage(original.getZahlungszielTage());
        dto.setLeistungsdatum(original.getLeistungsdatum());
        dto.setLeistungsdatumBis(original.getLeistungsdatumBis());
        dto.setHtmlInhalt(original.getHtmlInhalt());
        dto.setPositionenJson(ohneBetragspruefung ? null : original.getPositionenJson());
        dto.setRechnungsadresseOverride(original.getRechnungsadresseOverride());
        dto.setKundeId(original.getKunde() != null ? original.getKunde().getId() : null);
        dto.setProjektId(original.getProjekt() != null ? original.getProjekt().getId() : null);
        dto.setAnfrageId(original.getAnfrage() != null ? original.getAnfrage().getId() : null);
        dto.setVorgaengerId(original.getVorgaenger() != null ? original.getVorgaenger().getId() : null);
        return dto;
    }

    /**
     * Betrag wie beim Anlegen aus dem Projekt: Die Schlussrechnung bekommt dort den Restbetrag des
     * Vorgangs (ihr eigener Betrag hängt davon ab, was inzwischen sonst abgerechnet ist).
     */
    private BigDecimal betragFuerPruefung(AusgangsGeschaeftsDokument original) {
        if (original.getTyp() == AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG && original.getVorgaenger() != null) {
            return dokumentService.getAbrechnungsverlauf(original.getVorgaenger().getId()).getRestbetrag();
        }
        return original.getBetragNetto();
    }

    /**
     * Regeln aus {@code erstellen} ohne HTTP-Status (Restbetrag, Vorgang abgeschlossen,
     * Abrechnungsbasis) werfen {@link IllegalStateException} und werden zu 400 mit ihrer Meldung.
     * Meldungen mit Status bleiben, wie sie sind; andere Fehler werden nicht als Meldung an den
     * Nutzer weitergereicht.
     */
    private AusgangsGeschaeftsDokument erstelle(AusgangsGeschaeftsDokumentErstellenDto dto,
            AusgangsGeschaeftsDokument original, Long bearbeiterId, String ipAdresse) {
        try {
            return dokumentService.erstellen(dto, bearbeiterId, ipAdresse, original);
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        } catch (DataIntegrityViolationException e) {
            // Der Ersatz-Bezug (eindeutig) steht schon beim Anlegen am Dokument
            throw new ResponseStatusException(HttpStatus.CONFLICT, GLEICHZEITIG_ANGELEGT, e);
        }
    }

    /**
     * Holt zurück, was {@code erstellen} anders vergibt (den Ersatz-Bezug setzt es schon selbst): Es entfernt beim
     * Anlegen an der AB die Standard-Textbausteine (Typwechsel AB → Rechnung), vergibt die nächste
     * Abschlagsnummer und bekommt bei der einfachen Rechnung weder Betrag noch Positionen. Der Ersatz
     * übernimmt das alles unverändert von der stornierten Rechnung. Ausnahme Betrag der
     * Schlussrechnung: Er bleibt der aktuelle Restbetrag aus {@code erstellen}, denn seit dem Storno
     * kann sich der Vorgang geändert haben (z. B. ein weiterer Abschlag).
     */
    private void uebernimmInhalt(AusgangsGeschaeftsDokument neu, AusgangsGeschaeftsDokument original) {
        neu.setPositionenJson(original.getPositionenJson());
        if (original.getAbschlagsNummer() != null) {
            neu.setAbschlagsNummer(original.getAbschlagsNummer());
        }
        if (original.getBetragNetto() != null && original.getTyp() != AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG) {
            neu.setBetragNetto(original.getBetragNetto());
            neu.setBetragBrutto(SteuerRechnung.brutto(original.getBetragNetto(), DokumentBetrag.mwstSatz(neu)));
        }
        try {
            dokumentRepository.saveAndFlush(neu);
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, GLEICHZEITIG_ANGELEGT, e);
        }
    }

    /** Projekt- und Anfragepreis rechnete {@code erstellen} noch ohne den Betrag der einfachen Rechnung. */
    private void aktualisierePreise(AusgangsGeschaeftsDokument neu) {
        if (neu.getProjekt() != null) {
            projektpreisService.aktualisiereProjektPreisAusDokumenten(neu.getProjekt().getId());
        }
        if (neu.getAnfrage() != null) {
            projektpreisService.aktualisiereAnfragePreisAusDokumenten(neu.getAnfrage().getId());
        }
    }
}
