package org.example.kalkulationsprogramm.service.projektpreis;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Hält Auftragspreis und Bezahlt-/Beendet-Status eines Projekts sowie den Betrag einer Anfrage
 * aktuell – immer aus den Dokumenten, nie von Hand gepflegt. Welcher Betrag gilt, entscheidet die
 * reine Klasse {@link Auftragspreis}; dieser Dienst lädt Dokumente und Offene Posten, summiert die
 * Rechnungen und schreibt das Ergebnis.
 *
 * <p>Aufgerufen wird er, wann immer sich ein Dokument, ein Offener Posten oder dessen Bezahlt-Haken
 * ändert (Dokument-Service, Offene Posten, Datei-Upload, Storno-Neuauflage, Nachläufe).</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProjektpreisService {

    /** Rechnungstypen, die zur Rechnungssumme des Auftragspreises zählen (ohne Gutschrift und Storno). */
    private static final Set<AusgangsGeschaeftsDokumentTyp> RECHNUNGEN = EnumSet.of(
            AusgangsGeschaeftsDokumentTyp.RECHNUNG,
            AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG,
            AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG,
            AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG);

    private final AusgangsGeschaeftsDokumentRepository dokumentRepository;
    private final ProjektRepository projektRepository;
    private final AnfrageRepository anfrageRepository;
    private final ProjektDokumentRepository projektDokumentRepository;

    /**
     * Summiert die Rechnungen eines Projekts, die <strong>nicht</strong> aus einem
     * AusgangsGeschaeftsDokument stammen – also die im Offene-Posten-Bereich von Hand
     * nacherfassten Rechnungen (z.B. wenn die Rechnung außerhalb des Programms
     * geschrieben wurde).
     *
     * <p>Jede Rechnungsnummer zählt genau einmal: Nummern, die bereits als internes
     * Dokument erfasst sind, werden übersprungen (sonst würde derselbe Betrag doppelt
     * gezählt, weil intern gebuchte Rechnungen zusätzlich einen Offene-Posten-Eintrag
     * bekommen), und Dubletten innerhalb der nacherfassten Rechnungen ebenso.</p>
     *
     * <p>Einträge ohne Dokumentnummer werden übersprungen: Sie lassen sich weder gegen
     * die internen Dokumente abgleichen noch untereinander unterscheiden – mitzuzählen
     * hieße, eine Doppelzählung in Kauf zu nehmen.</p>
     *
     * @param bekannteRechnungsnummern Dokumentnummern der internen Rechnungen des Projekts,
     *                                 <strong>einschließlich stornierter</strong> – deren
     *                                 Offene-Posten-Eintrag bleibt beim Stornieren bestehen
     *                                 und darf den Auftragspreis nicht wiederbeleben
     */
    private BigDecimal summiereNacherfassteRechnungen(Long projektId, Set<String> bekannteRechnungsnummern) {
        Set<String> bereitsGezaehlt = new HashSet<>();
        BigDecimal summe = BigDecimal.ZERO;

        for (ProjektGeschaeftsdokument rechnung : projektDokumentRepository.findRechnungenFuerPreisberechnung(projektId)) {
            String nummer = rechnung.getDokumentid();
            if (nummer == null) continue;
            if (bekannteRechnungsnummern.contains(nummer)) continue;
            if (!bereitsGezaehlt.add(nummer)) continue;
            if (rechnung.getBruttoBetrag() != null) {
                summe = summe.add(rechnung.getBruttoBetrag());
            }
        }
        return summe;
    }

    /**
     * Berechnet bruttoPreis und bezahlt-Status eines Projekts on-the-fly
     * aus den Dokumenten. Der Preis wird nie von Hand gepflegt.
     *
     * Logik (Regeln in {@link Auftragspreis}):
     * - Endabrechnung vorhanden – jeder Vorgang hat eine gestellte, nicht stornierte Rechnung
     *   oder Schlussrechnung, es gibt eine solche Rechnung ohne Vorgang, oder das Projekt wurde
     *   von Hand beendet ({@code abgeschlossen} + {@code abgeschlossenManuell}) und es gibt
     *   Rechnungen: Auftragspreis = Summe aller eindeutigen Rechnungen, auch wenn sie höher
     *   oder niedriger als Angebot/AB ist.
     * - Noch keine Endabrechnung (nur Abschlags-/Teilrechnungen oder keine): der höhere Betrag
     *   aus Vorgangspreis ({@link Auftragspreis#vorgangsPreis}: Childobjekt zählt,
     *   Nachtragsangebote addieren sich, fehlender Betrag kommt aus den Positionen) und
     *   Rechnungssumme.
     * - Kein Angebot, keine AB (z.B. Reparatur, die direkt berechnet wird, oder eine
     *   extern geschriebene und hier nur nacherfasste Rechnung): Summe der Rechnungen.
     * - Rechnungssumme = Rechnung, Teil-, Abschlags- und Schlussrechnung (die Schlussrechnung
     *   trägt nur den Rest), ohne stornierte; Storno-Dokumente und Gutschriften zählen nicht,
     *   dazu die von Hand nacherfassten Rechnungen (jede Nummer einmal).
     * - bezahlt = true erst, wenn die (nicht-stornierten) Rechnungen den Projekt-Preis
     *   inkl. Nachträgen abdecken, keine davon mehr ein ungebuchter Entwurf ist, kein
     *   Offener Posten mehr unbezahlt ist und die bezahlten Rechnungen den Preis erreichen.
     * - abgeschlossen = true wenn bezahlt = true (außer der Haken wurde von Hand gesetzt).
     */
    @Transactional
    public void aktualisiereProjektPreisAusDokumenten(Long projektId) {
        berechneProjektPreisUndStatus(projektId);
    }

    /**
     * Kern von {@link #aktualisiereProjektPreisAusDokumenten(Long)}. Bewusst ohne
     * {@code @Transactional} und privat, damit der interne Aufruf aus
     * {@link #trageFehlendePreiseNach()} nicht am Proxy vorbeiläuft.
     *
     * @return der Auftragspreis, der danach am Projekt steht, oder {@code null},
     *         wenn es das Projekt nicht gibt
     */
    private BigDecimal berechneProjektPreisUndStatus(Long projektId) {
        if (projektId == null) return null;

        Projekt projekt = projektRepository.findById(projektId).orElse(null);
        if (projekt == null) return null;

        List<AusgangsGeschaeftsDokument> alleDokumente =
                dokumentRepository.findByProjektIdOrderByDatumDesc(projektId);

        // Stornierte Dokumente ausfiltern
        List<AusgangsGeschaeftsDokument> aktive = alleDokumente.stream()
                .filter(d -> !d.isStorniert())
                .toList();

        // Preis aus den Vorgängen (Childobjekt zählt, Nachtragsangebote addieren sich).
        BigDecimal vorgangsPreis = Auftragspreis.vorgangsPreis(aktive);

        // Stornierte Rechnungen sind bereits über !isStorniert() ausgeschlossen,
        // daher werden Storno-Dokumente (negative Beträge) NICHT mehr abgezogen,
        // um doppelte Berücksichtigung zu vermeiden.
        BigDecimal summeInterneRechnungen = aktive.stream()
                .filter(d -> RECHNUNGEN.contains(d.getTyp()))
                .map(d -> d.getBetragBrutto() != null ? d.getBetragBrutto() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Bewusst aus ALLEN Dokumenten (auch stornierten): Beim Stornieren bleibt der
        // Offene-Posten-Eintrag mit derselben Nummer bestehen. Stünde die Nummer hier
        // nicht drin, käme der stornierte Betrag über den Umweg der "nacherfassten"
        // Rechnungen wieder in den Auftragspreis zurück.
        Set<String> bekannteRechnungsnummern = alleDokumente.stream()
                .filter(d -> RECHNUNGEN.contains(d.getTyp()))
                .map(AusgangsGeschaeftsDokument::getDokumentNummer)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        BigDecimal summeRechnungen = summeInterneRechnungen
                .add(summiereNacherfassteRechnungen(projektId, bekannteRechnungsnummern));

        // Endabrechnung (Schlussrechnung/Rechnung je Vorgang oder von Hand beendet): die
        // Rechnungen gelten, auch wenn sie günstiger sind. Sonst der höhere Betrag aus
        // Angebot/AB/Nachträgen und Rechnungen. Ohne Angebot/AB zählt die Rechnungssumme.
        // "Von Hand beendet" nur mit Handentscheidung – abgeschlossen allein setzt die
        // Automatik unten selbst, das darf nicht auf den Preis zurückwirken.
        boolean vonHandBeendet = projekt.isAbgeschlossen() && projekt.isAbgeschlossenManuell()
                && summeRechnungen.signum() > 0;
        boolean endabrechnung = vonHandBeendet || Auftragspreis.hatEndabrechnung(aktive);
        BigDecimal neuerBruttoPreis = Auftragspreis.waehle(vorgangsPreis, summeRechnungen, endabrechnung);

        // Ohne jedes preisrelevante Dokument bleibt der bisherige Wert stehen –
        // sonst würden Altprojekte ohne Dokumente auf 0 zurückfallen.
        if (neuerBruttoPreis.compareTo(BigDecimal.ZERO) > 0) {
            projekt.setBruttoPreis(neuerBruttoPreis);
        }

        // Maßgeblich ist der Preis, der tatsächlich am Projekt steht. Sonst würde ein
        // Projekt mit hinterlegtem Preis, aber ohne preisrelevante Dokumente, bei jedem
        // beliebigen Datei-Upload auf "nicht bezahlt" zurückfallen.
        BigDecimal massgeblicherPreis = projekt.getBruttoPreis() != null
                ? projekt.getBruttoPreis()
                : BigDecimal.ZERO;

        // Bezahlt (und damit automatisch beendet) ist ein Projekt erst, wenn
        //  1. die Rechnungen den kompletten Auftragspreis inkl. Nachträgen abdecken
        //     (alle Teil-/Schlussrechnungen sind geschrieben),
        //  2. keine Rechnung mehr ein ungebuchter Entwurf ist – der Offene-Posten-Eintrag
        //     entsteht erst beim Buchen, vorher würde die Prüfung unten sie übersehen,
        //  3. kein Offener Posten mehr unbezahlt ist und
        //  4. die bezahlten Rechnungen den kompletten Auftragspreis erreichen.
        // Das bloße Schreiben einer Rechnung beendet ein Projekt also nicht.
        BigDecimal preisMitToleranz = massgeblicherPreis.subtract(new BigDecimal("0.01"));
        boolean alleRechnungenGeschrieben = massgeblicherPreis.compareTo(BigDecimal.ZERO) > 0
                && summeRechnungen.compareTo(preisMitToleranz) >= 0;
        boolean ungebuchteRechnungVorhanden = aktive.stream()
                .anyMatch(d -> RECHNUNGEN.contains(d.getTyp()) && !d.isGebucht());
        boolean keineOffenenPosten = !projektDokumentRepository.existsOffenePostenByProjektId(projektId);
        BigDecimal bezahlteSumme = projektDokumentRepository.sumBezahlteRechnungenByProjektId(projektId);
        boolean vollstaendigBezahlt = alleRechnungenGeschrieben
                && !ungebuchteRechnungVorhanden
                && keineOffenenPosten
                && bezahlteSumme != null
                && bezahlteSumme.compareTo(preisMitToleranz) >= 0;

        // Haken "Beendet" von Hand gesetzt/entfernt? Dann hat der Benutzer Vorrang
        // und die Automatik fasst "abgeschlossen" nicht mehr an.
        boolean automatikDarfBeenden = !projekt.isAbgeschlossenManuell();
        if (vollstaendigBezahlt) {
            projekt.setBezahlt(true);
            if (automatikDarfBeenden) {
                projekt.setAbgeschlossen(true);
            }
        } else {
            projekt.setBezahlt(false);
            // Nur bei konkret offenen Rechnungen wieder öffnen – Altprojekte ohne
            // Dokumente sollen durch einen beliebigen Datei-Upload nicht aufgehen.
            boolean offeneRechnungVorhanden = !keineOffenenPosten || ungebuchteRechnungVorhanden;
            if (offeneRechnungVorhanden && automatikDarfBeenden) {
                projekt.setAbgeschlossen(false);
            }
        }

        projektRepository.save(projekt);
        return massgeblicherPreis;
    }

    /**
     * Trägt den Auftragspreis bei allen Projekten nach, bei denen noch keiner
     * hinterlegt ist (Preis 0 oder leer). Projekte mit vorhandenem Preis werden
     * nicht angefasst.
     *
     * <p>Gedacht als einmaliger Nachlauf für Altbestände, die vor der automatischen
     * Preisableitung angelegt wurden – etwa Reparaturen, die direkt berechnet wurden
     * und deshalb nie einen Preis bekommen haben.</p>
     *
     * <p>Die Menge ist durch die Bedingung "Preis 0 oder leer" begrenzt und schrumpft mit
     * jedem Lauf, weil befüllte Projekte beim nächsten Mal nicht mehr in die Auswahl
     * fallen. Der Lauf läuft in einer Transaktion – bei einem Fehler bleibt der Bestand
     * unverändert, was für eine Korrekturaktion an Auftragspreisen gewollt ist.</p>
     *
     * @return wie viele Projekte geprüft wurden und bei wie vielen ein Preis gesetzt wurde
     */
    @Transactional
    public PreisNachtragErgebnis trageFehlendePreiseNach() {
        List<Long> projektIds = projektRepository.findIdsOhneBruttoPreis();
        int nachgetragen = 0;

        for (Long projektId : projektIds) {
            BigDecimal preis = berechneProjektPreisUndStatus(projektId);
            if (preis != null && preis.compareTo(BigDecimal.ZERO) > 0) {
                nachgetragen++;
            }
        }

        log.info("Preis-Nachlauf abgeschlossen: {} von {} Projekten ohne Preis konnten aus Dokumenten befüllt werden.",
                nachgetragen, projektIds.size());
        return new PreisNachtragErgebnis(projektIds.size(), nachgetragen);
    }

    /**
     * Ergebnis von {@link #trageFehlendePreiseNach()}.
     *
     * @param geprueft    Projekte ohne Auftragspreis, die durchgerechnet wurden
     * @param nachgetragen Projekte, die daraufhin einen Preis bekommen haben
     */
    public record PreisNachtragErgebnis(int geprueft, int nachgetragen) {
    }

    /**
     * Berechnet den Betrag (Brutto) eines Anfrages on-the-fly
     * aus den AusgangsGeschaeftsDokumenten.
     *
     * Logik analog zu Projekt: Der Betrag ergibt sich aus
     * {@link Auftragspreis#vorgangsPreis} (Childobjekt zählt, Nachtragsangebote
     * addieren sich) und wird immer aktuell gehalten, sobald Dokumente einen
     * Preis liefern.
     */
    @Transactional
    public void aktualisiereAnfragePreisAusDokumenten(Long anfrageId) {
        if (anfrageId == null) return;

        Anfrage anfrage = anfrageRepository.findById(anfrageId).orElse(null);
        if (anfrage == null) return;

        List<AusgangsGeschaeftsDokument> alleDokumente =
                dokumentRepository.findByAnfrageIdOrderByDatumDesc(anfrageId);

        // Stornierte Dokumente ausfiltern
        List<AusgangsGeschaeftsDokument> aktive = alleDokumente.stream()
                .filter(d -> !d.isStorniert())
                .toList();

        // Aktuellen Betrag (Brutto) aus den Vorgängen berechnen.
        BigDecimal neuerBetrag = Auftragspreis.vorgangsPreis(aktive);

        // Betrag immer aktuell halten, sobald Dokumente einen Preis liefern.
        // Ohne gültiges Dokument (neuerBetrag == 0) bleibt der zuletzt berechnete Betrag stehen
        // (z. B. aus einem hochgeladenen ZUGFeRD-Angebot). Von Hand wird er nicht mehr erfasst.
        if (neuerBetrag.compareTo(BigDecimal.ZERO) > 0) {
            anfrage.setBetrag(neuerBetrag);
        }
        anfrageRepository.save(anfrage);
    }
}
