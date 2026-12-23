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
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.BauleistungDto;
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
 *   <li>Sonst erbt ein neues Dokument die Bauleistung nach § 13b UStG von seinem Vorgänger (Angebot →
 *       Auftragsbestätigung → Rechnung), solange die Firma kein Kleinunternehmer ist. Ob der Kunde noch
 *       passt, prüft erst das Buchen.</li>
 *   <li>Sonst gilt die Firmeneinstellung „Kleinunternehmer (§ 19 UStG)“.</li>
 * </ol>
 *
 * <p>§ 13b schaltet der Nutzer je Dokument ein ({@link BauleistungDto}); die Firmeneinstellung ergibt
 * sie nie. Die Bedingungen am Kunden stehen in {@link Bauleistung13b}.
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
     * @param vorschlag   Steuerart, auf die sich das noch änderbare Dokument umstellen lässt; sonst {@code null}
     * @param grund       woher der Vorschlag kommt; {@code null} ohne Vorschlag
     * @param sperrgrund  warum das Umstellen trotzdem nicht geht; {@code null}, wenn es geht
     * @param bauleistung Schalter „Bauleistung an Baubetrieb (§ 13b)“; {@code null} = kein Schalter
     */
    public record Umstellung(Steuerart vorschlag, SteuerartVorschlagGrund grund, String sperrgrund,
                             BauleistungDto bauleistung) {
        private static final Umstellung KEINE = new Umstellung(null, null, null, null);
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
        return bindendeImVorgang(vorgaenger, null).orElseGet(() -> {
            Steuerart firma = aktuell();
            boolean erbtBauleistung = firma == Steuerart.REGEL && vorgaenger != null
                    && vorgaenger.getSteuerart() == Steuerart.BAULEISTUNG_13B;
            return erbtBauleistung ? Steuerart.BAULEISTUNG_13B : firma;
        });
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
     * Rechnung ab, führt der Vorschlag dorthin zurück. Sonst zählt die Firmeneinstellung; eine
     * bewusst eingeschaltete Bauleistung nach § 13b UStG verträgt sich mit der Regelbesteuerung und
     * löst keinen Vorschlag aus.
     */
    public Umstellung umstellung(AusgangsGeschaeftsDokument dokument) {
        if (istSteuerFest(dokument) || !istUmstellbar(dokument)) {
            return Umstellung.KEINE;
        }
        Steuerart jetzt = dokument.getSteuerart();
        Steuerart firma = aktuell();
        Optional<Steuerart> bindend = bindendeImVorgang(dokument, dokument.getId());
        BauleistungDto bauleistung = schalter(dokument, firma, bindend);
        if (bindend.isPresent() && bindend.get() != jetzt) {
            return new Umstellung(bindend.get(), SteuerartVorschlagGrund.VORGANG,
                    sperrgrund(dokument, bindend.get(), bindend), bauleistung);
        }
        if (jetzt == firma || (jetzt == Steuerart.BAULEISTUNG_13B && firma == Steuerart.REGEL)) {
            return new Umstellung(null, null, null, bauleistung);
        }
        return new Umstellung(firma, dokument.getErsatzFuer() != null ? SteuerartVorschlagGrund.ERSATZRECHNUNG
                : SteuerartVorschlagGrund.FIRMENEINSTELLUNG, sperrgrund(dokument, firma, bindend), bauleistung);
    }

    /** Schalter für § 13b; beim Kleinunternehmer nie, dort führt nur der Vorschlag von § 13b zurück. */
    private static BauleistungDto schalter(AusgangsGeschaeftsDokument dokument, Steuerart firma,
                                           Optional<Steuerart> bindend) {
        if (firma != Steuerart.REGEL) {
            return null;
        }
        boolean aktiv = dokument.getSteuerart() == Steuerart.BAULEISTUNG_13B;
        return new BauleistungDto(aktiv,
                sperrgrund(dokument, aktiv ? Steuerart.REGEL : Steuerart.BAULEISTUNG_13B, bindend));
    }

    /**
     * Darf das Dokument auf {@code ziel} umgestellt werden? Erlaubt ist die Steuerart der gestellten
     * Rechnung im Vorgang, die der Firmeneinstellung und bei Regelbesteuerung zusätzlich § 13b UStG.
     * Ein Kleinunternehmer kommt von § 13b also nie auf 19 % (Steuerschuld nach § 14c UStG). Ob etwas
     * im Weg steht, sagt {@link #sperrgrund}.
     */
    public boolean istErlaubtesZiel(AusgangsGeschaeftsDokument dokument, Steuerart ziel) {
        Steuerart firma = aktuell();
        return ziel == firma
                || (ziel == Steuerart.BAULEISTUNG_13B && firma == Steuerart.REGEL)
                || bindendeImVorgang(dokument, dokument.getId()).filter(art -> art == ziel).isPresent();
    }

    /**
     * Prüft vor dem Buchen und Verschicken einer Rechnung, ob ihre Umsatzsteuer zur schon gestellten
     * Rechnung im Vorgang passt und bei § 13b UStG der Kunde alle Angaben hat. Storno, Gutschrift und
     * alles, was keine Rechnung ist, bleibt frei.
     *
     * @throws ResponseStatusException 400, wenn im Vorgang schon anders abgerechnet wurde oder am Kunden
     *                                 etwas für § 13b fehlt
     */
    public void pruefeBuchbar(AusgangsGeschaeftsDokument dokument) {
        if (!BINDENDE_TYPEN.contains(dokument.getTyp())) {
            return;
        }
        if (sperrgrund(dokument, dokument.getSteuerart()) != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, NICHT_BUCHBAR);
        }
        String fehltAmKunden = dokument.getSteuerart() == Steuerart.BAULEISTUNG_13B
                ? Bauleistung13b.kundenSperrgrund(dokument) : null;
        if (fehltAmKunden != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, fehltAmKunden);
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

    /**
     * Grund gegen das Umstellen auf {@code ziel}: Im Vorgang wurde schon anders abgerechnet, oder zum
     * Einschalten von § 13b UStG fehlt etwas am Kunden. {@code null}, wenn nichts im Weg steht.
     */
    public String sperrgrund(AusgangsGeschaeftsDokument dokument, Steuerart ziel) {
        return sperrgrund(dokument, ziel, bindendeImVorgang(dokument, dokument.getId()));
    }

    private static String sperrgrund(AusgangsGeschaeftsDokument dokument, Steuerart ziel, Optional<Steuerart> bindend) {
        if (bindend.isPresent() && bindend.get() != ziel) {
            return SPERRGRUND_ANDERE_RECHNUNG;
        }
        boolean einschalten = ziel == Steuerart.BAULEISTUNG_13B && dokument.getSteuerart() != ziel;
        return einschalten ? Bauleistung13b.kundenSperrgrund(dokument) : null;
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
