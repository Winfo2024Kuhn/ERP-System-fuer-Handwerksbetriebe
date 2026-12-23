package org.example.kalkulationsprogramm.service.steuer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.domain.SteuerartVorschlagGrund;
import org.example.kalkulationsprogramm.repository.AusgangsDokumentStandRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.service.rechnung.GestellteRechnungen;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Bestimmt die Umsatzsteuer eines Ausgangsdokuments (Issue #486). Immer der Server, nie der Client:
 *
 * <ol>
 *   <li>Storno, Gutschrift und Ersatzrechnung übernehmen Steuerart und Satz des Originals. Die
 *       Ersatzrechnung lässt sich danach umstellen wie jeder andere Entwurf.</li>
 *   <li>Gibt es im selben Vorgang schon eine gestellte, nicht stornierte Rechnung, gilt deren
 *       Steuerart, sonst ginge die Schlussrechnung nicht auf.</li>
 *   <li>Sonst gilt die Firmeneinstellung „Kleinunternehmer (§ 19 UStG)“.</li>
 * </ol>
 */
@Service
@RequiredArgsConstructor
public class SteuerartErmittlung {

    /** Text zu {@link Umstellung#sperrgrund()}. */
    public static final String SPERRGRUND_ANDERE_RECHNUNG =
            "In diesem Auftrag gibt es schon eine Rechnung mit anderer Umsatzsteuer. "
                    + "Klär das bitte mit deinem Steuerberater.";

    static final String NICHT_BUCHBAR = "In diesem Auftrag gibt es schon eine Rechnung mit anderer Umsatzsteuer. "
            + "Stell die Umsatzsteuer erst um.";

    static final String STAND_FREMD = "Dieser Stand gehört nicht zum Dokument.";

    /** Rechnungen, deren Umsatzsteuer für den Vorgang bindend ist (ohne Gutschrift und Storno). */
    private static final Set<AusgangsGeschaeftsDokumentTyp> BINDENDE_TYPEN = Collections.unmodifiableSet(EnumSet.of(
            AusgangsGeschaeftsDokumentTyp.RECHNUNG, AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG,
            AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG));

    private final FirmeninformationRepository firmeninformationRepository;
    private final AusgangsGeschaeftsDokumentRepository dokumentRepository;
    private final AusgangsDokumentStandRepository standRepository;

    /**
     * Was der Editor zum Umstellen anbietet.
     *
     * @param vorschlag  Steuerart, auf die sich das noch änderbare Dokument umstellen lässt; sonst {@code null}
     * @param grund      woher der Vorschlag kommt; {@code null} ohne Vorschlag
     * @param sperrgrund warum das Umstellen trotzdem nicht geht; {@code null}, wenn es geht
     */
    public record Umstellung(Steuerart vorschlag, SteuerartVorschlagGrund grund, String sperrgrund) {
        private static final Umstellung KEINE = new Umstellung(null, null, null);
    }

    /** Steuerart der Firmeneinstellung; ohne Firmendaten die Regelbesteuerung. */
    public Steuerart aktuell() {
        return Steuerart.fuerEinstellung(firmeninformationRepository.findFirmeninformation()
                .map(Firmeninformation::isKleinunternehmer).orElse(false));
    }

    /**
     * Setzt Steuerart und Satz an einem neuen Dokument; Typ, Vorgänger und Ersatz-Bezug müssen schon
     * feststehen. Storno, Gutschrift und Ersatzrechnung bekommen beides vom Original.
     */
    public void setzeFuerNeues(AusgangsGeschaeftsDokument neu) {
        AusgangsGeschaeftsDokument original = neu.getErsatzFuer() != null ? neu.getErsatzFuer()
                : istSteuerFest(neu) ? neu.getVorgaenger() : null;
        if (original != null) {
            neu.uebernimmSteuerVon(original);
        } else {
            neu.wendeSteuerartAn(fuerNeuesDokument(neu.getVorgaenger()));
        }
    }

    /** Steuerart für ein neues Dokument unter {@code vorgaenger} ({@code null} = ohne Vorgänger). */
    public Steuerart fuerNeuesDokument(AusgangsGeschaeftsDokument vorgaenger) {
        return bindendeImVorgang(vorgaenger, null).orElseGet(this::aktuell);
    }

    /**
     * Umsatzsteuer für ein PDF oder eine E-Rechnung: Ist die Nummer einem gespeicherten Dokument
     * zuzuordnen, gewinnen dessen Steuerart und Satz, sonst die angefragte, sonst die Firmeneinstellung.
     */
    public DokumentSteuer fuerDokumentnummer(String dokumentnummer, Steuerart angefragt) {
        return gespeichertes(dokumentnummer).map(DokumentSteuer::aus)
                .orElseGet(() -> DokumentSteuer.fuer(angefragt != null ? angefragt : aktuell()));
    }

    /**
     * Umsatzsteuer für den Ausdruck. Mit {@code standId} zählt die Steuer dieses gespeicherten Stands,
     * auch wenn das Dokument inzwischen umgestellt wurde; sonst {@link #fuerDokumentnummer}.
     *
     * @throws ResponseStatusException 400, wenn der Stand nicht zum Dokument mit dieser Nummer gehört
     */
    public DokumentSteuer fuerAusdruck(String dokumentnummer, Long standId, Steuerart angefragt) {
        if (standId == null) {
            return fuerDokumentnummer(dokumentnummer, angefragt);
        }
        return gespeichertes(dokumentnummer)
                .flatMap(dokument -> standRepository.findByIdAndDokumentId(standId, dokument.getId()))
                .map(DokumentSteuer::aus)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, STAND_FREMD));
    }

    private Optional<AusgangsGeschaeftsDokument> gespeichertes(String dokumentnummer) {
        return dokumentnummer == null || dokumentnummer.isBlank() ? Optional.empty()
                : dokumentRepository.findByDokumentNummer(dokumentnummer.trim());
    }

    /**
     * Bietet das Umstellen an. Zuerst zählt der Vorgang: Weicht das Dokument von der schon gestellten
     * Rechnung ab, führt der Vorschlag dorthin zurück. Sonst zählt die Firmeneinstellung.
     */
    public Umstellung umstellung(AusgangsGeschaeftsDokument dokument) {
        if (istSteuerFest(dokument) || !istUmstellbar(dokument)) {
            return Umstellung.KEINE;
        }
        Optional<Steuerart> bindend = bindendeImVorgang(dokument, dokument.getId());
        if (bindend.isPresent() && bindend.get() != dokument.getSteuerart()) {
            return new Umstellung(bindend.get(), SteuerartVorschlagGrund.VORGANG, null);
        }
        Steuerart ziel = aktuell();
        if (dokument.getSteuerart() == ziel) {
            return Umstellung.KEINE;
        }
        return new Umstellung(ziel, dokument.getErsatzFuer() != null ? SteuerartVorschlagGrund.ERSATZRECHNUNG
                : SteuerartVorschlagGrund.FIRMENEINSTELLUNG, bindend.isPresent() ? SPERRGRUND_ANDERE_RECHNUNG : null);
    }

    /**
     * Darf das Dokument auf {@code ziel} umgestellt werden? Erlaubt ist die Steuerart der gestellten
     * Rechnung im Vorgang, ohne solche Rechnung die der Firmeneinstellung.
     */
    public boolean istErlaubtesZiel(AusgangsGeschaeftsDokument dokument, Steuerart ziel) {
        return bindendeImVorgang(dokument, dokument.getId()).filter(art -> art == ziel).isPresent()
                || ziel == aktuell();
    }

    /**
     * Prüft vor dem Buchen und Verschicken einer Rechnung, ob ihre Umsatzsteuer zur schon gestellten
     * Rechnung im Vorgang passt. Storno, Gutschrift und alles, was keine Rechnung ist, bleibt frei.
     *
     * @throws ResponseStatusException 400, wenn im Vorgang schon anders abgerechnet wurde
     */
    public void pruefeBuchbar(AusgangsGeschaeftsDokument dokument) {
        if (BINDENDE_TYPEN.contains(dokument.getTyp()) && sperrgrund(dokument, dokument.getSteuerart()) != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, NICHT_BUCHBAR);
        }
    }

    /** Hängt die Steuer des Dokuments fest am Original (Storno, Gutschrift)? */
    public static boolean istSteuerFest(AusgangsGeschaeftsDokument dokument) {
        return dokument.getTyp() == AusgangsGeschaeftsDokumentTyp.STORNO
                || dokument.getTyp() == AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT;
    }

    /** Noch änderbar: bearbeitbar und als Rechnung noch nicht verschickt. */
    public static boolean istUmstellbar(AusgangsGeschaeftsDokument dokument) {
        return dokument.istBearbeitbar() && !GestellteRechnungen.istGestellt(dokument);
    }

    /** Grund gegen das Umstellen auf {@code ziel}: Im Vorgang wurde schon anders abgerechnet. */
    public String sperrgrund(AusgangsGeschaeftsDokument dokument, Steuerart ziel) {
        return bindendeImVorgang(dokument, dokument.getId()).filter(art -> art != ziel)
                .map(art -> SPERRGRUND_ANDERE_RECHNUNG).orElse(null);
    }

    /**
     * Steuerart der neuesten gestellten Rechnung im Vorgang. Der Vorgang ist der ganze Baum aus
     * Angebot, Auftragsbestätigungen und ihren Rechnungen, egal an welcher Stelle {@code start} steht.
     */
    private Optional<Steuerart> bindendeImVorgang(AusgangsGeschaeftsDokument start, Long ausserId) {
        if (start == null) {
            return Optional.empty();
        }
        List<AusgangsGeschaeftsDokument> gefunden = new ArrayList<>();
        Set<Long> besucht = new HashSet<>();
        Deque<AusgangsGeschaeftsDokument> offen = new ArrayDeque<>();
        offen.add(wurzel(start));
        while (!offen.isEmpty()) {
            AusgangsGeschaeftsDokument dok = offen.poll();
            if (dok.getId() == null || !besucht.add(dok.getId())) {
                continue;
            }
            if (BINDENDE_TYPEN.contains(dok.getTyp())) {
                gefunden.add(dok);
            } else {
                offen.addAll(dokumentRepository.findByVorgaengerIdOrderByErstelltAmAsc(dok.getId()));
            }
        }
        return gefunden.stream()
                .filter(dok -> GestellteRechnungen.istGestellt(dok) && !dok.isStorniert())
                .filter(dok -> !Objects.equals(dok.getId(), ausserId))
                .max(Comparator.comparing(AusgangsGeschaeftsDokument::getId))
                .map(AusgangsGeschaeftsDokument::getSteuerart);
    }

    private static AusgangsGeschaeftsDokument wurzel(AusgangsGeschaeftsDokument start) {
        AusgangsGeschaeftsDokument oben = start;
        Set<Long> besucht = new HashSet<>();
        while (oben.getVorgaenger() != null && besucht.add(oben.getId())) {
            oben = oben.getVorgaenger();
        }
        return oben;
    }
}
