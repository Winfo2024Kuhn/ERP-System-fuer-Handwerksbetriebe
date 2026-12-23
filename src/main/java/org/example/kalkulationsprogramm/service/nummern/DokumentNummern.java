package org.example.kalkulationsprogramm.service.nummern;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Nummer eines Ausgangsdokuments (Angebot bis Stornorechnung) nach der Regel des Betriebs. Ausgeliefert
 * wie bisher „RE-2026/12/00043“: alle Typen zählen gemeinsam, jeden Monat neu.
 *
 * <p>Ist „Folgedokumente übernehmen die Nummer“ eingestellt, bekommt ein Dokument mit Vorgänger dessen
 * Zahl mit eigenem Kürzel, ohne dass der Zähler weiterläuft: AG-2026-7 → AB-2026-7 → RE-2026-7. Ist die
 * fertige Nummer schon vergeben – auch an einen gelöschten Entwurf –, kommt hinten -2, -3 … dazu. Hat im
 * Vorgang noch kein Dokument eine solche Zahl (Dokumente von vor der Umstellung), zählt es neu.</p>
 *
 * <p>Läuft in der Transaktion, die das Dokument speichert.</p>
 */
@Component
@RequiredArgsConstructor
public class DokumentNummern {

    private final NummernRegeln regeln;
    private final MusterNummern musterNummern;
    private final VergebeneNummern vergebene;
    private final AusgangsGeschaeftsDokumentRepository dokumentRepository;
    private final Clock clock;

    /**
     * Setzt {@code dokumentNummer} und bei Übernahme {@code nummerBasis}. Typ, Kunde, Projekt, Anfrage,
     * Vorgänger und Ersatz-Bezug müssen vorher gesetzt sein.
     */
    public void vergib(AusgangsGeschaeftsDokument dokument) {
        if (!dokument.getTyp().hatNummernkreis()) {
            throw new IllegalStateException("Mahn-Typen bekommen keine eigene Dokumentnummer: " + dokument.getTyp());
        }
        NummernRegelWerte regel = regeln.geltende(NummernBereich.DOKUMENT);
        String praefix = regel.praefix(dokument.getTyp());
        if (!regel.folgedokumenteUebernehmen()) {
            dokument.setDokumentNummer(pruefeLaenge(praefix + neueBasis(regel, dokument) + regel.suffix()));
            return;
        }
        Optional<String> uebernommen = basisDesVorgangs(dokument);
        if (uebernommen.isPresent()) {
            dokument.setNummerBasis(uebernommen.get());
            // Zwei Folgedokumente desselben Vorgangs suchen ihre Endung nacheinander
            dokumentRepository.findFirstByNummerBasisOrderByIdAsc(uebernommen.get());
            dokument.setDokumentNummer(mitFreierEndung(pruefeLaenge(praefix + uebernommen.get() + regel.suffix())));
            return;
        }
        String basis = neueBasis(regel, dokument);
        dokument.setDokumentNummer(pruefeLaenge(praefix + basis + regel.suffix()));
        dokument.setNummerBasis(basis);
    }

    private String neueBasis(NummernRegelWerte regel, AusgangsGeschaeftsDokument dokument) {
        return musterNummern.vergib(regel, LocalDate.now(clock), kunde(dokument), vergebene.nach(regel));
    }

    private String mitFreierEndung(String nummer) {
        String kandidat = nummer;
        for (int endung = 2; vergebene.dokumentVergeben(List.of(kandidat)); endung++) {
            kandidat = nummer + "-" + endung;
        }
        return kandidat;
    }

    /** Zahl des nächsten Vorfahren, der eine hat. Der Ersatz einer stornierten Rechnung zählt als Folge von ihr. */
    private static Optional<String> basisDesVorgangs(AusgangsGeschaeftsDokument dokument) {
        Set<AusgangsGeschaeftsDokument> besucht = new HashSet<>();
        AusgangsGeschaeftsDokument vorfahre = vorfahre(dokument);
        while (vorfahre != null && besucht.add(vorfahre)) {
            if (vorfahre.getNummerBasis() != null) {
                return Optional.of(vorfahre.getNummerBasis());
            }
            vorfahre = vorfahre(vorfahre);
        }
        return Optional.empty();
    }

    private static AusgangsGeschaeftsDokument vorfahre(AusgangsGeschaeftsDokument dokument) {
        return dokument.getErsatzFuer() != null ? dokument.getErsatzFuer() : dokument.getVorgaenger();
    }

    private static NummernKunde kunde(AusgangsGeschaeftsDokument dokument) {
        if (dokument.getKunde() != null) {
            return NummernKunde.von(dokument.getKunde());
        }
        if (dokument.getProjekt() != null && dokument.getProjekt().getKundenId() != null) {
            return NummernKunde.von(dokument.getProjekt().getKundenId());
        }
        return dokument.getAnfrage() == null ? null : NummernKunde.von(dokument.getAnfrage().getKunde());
    }

    static String pruefeLaenge(String nummer) {
        if (nummer.length() > NummernRegelPruefung.MAX_NUMMER) {
            throw NummernFehler.meldung("Die Nummer würde länger als " + NummernRegelPruefung.MAX_NUMMER
                    + " Zeichen. Bitte kürze die Kundennummer oder das Muster unter Einstellungen → Nummern für Belege.");
        }
        return nummer;
    }
}
