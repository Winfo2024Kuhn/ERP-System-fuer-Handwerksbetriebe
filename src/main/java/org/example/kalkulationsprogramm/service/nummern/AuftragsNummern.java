package org.example.kalkulationsprogramm.service.nummern;

import java.time.Clock;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Auftragsnummern nach der Einstellung des Betriebs. Mitgeliefert ({@link StandardAuftragsnummer}) schlägt
 * der Server nur vor und der Dialog schickt die Nummer mit. Bei eigenem Muster vergibt der Server die
 * Nummer erst beim Speichern, in derselben Transaktion.
 *
 * <p>Jahr und Monat kommen aus dem Anlagedatum des Auftrags, ohne Datum gilt heute.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuftragsNummern {

    private final NummernRegeln regeln;
    private final MusterNummern musterNummern;
    private final VergebeneNummern vergebene;
    private final StandardAuftragsnummer standard;
    private final Clock clock;

    public boolean eigenesMuster() {
        return regeln.geltende(NummernBereich.AUFTRAG).eigenesMuster();
    }

    /** Vorschlag nach dem mitgelieferten Schema. */
    public StandardAuftragsnummer.Vorschlag standard(LocalDate anlegedatum, Long kundeId) {
        return standard.ermittle(tag(anlegedatum), kundeId);
    }

    /**
     * Verbraucht die nächste Nummer nach eigenem Muster.
     *
     * @throws ResponseStatusException 400 mit Klartext, z. B. wenn das Muster einen Kunden braucht
     */
    public String vergib(LocalDate anlegedatum, NummernKunde kunde) {
        NummernRegelWerte regel = regeln.geltende(NummernBereich.AUFTRAG);
        return fertig(regel, musterNummern.vergib(regel, tag(anlegedatum), kunde, vergebene.nach(regel)));
    }

    /** Voraussichtliche Nummer nach eigenem Muster, verbraucht nichts; Fehler wie {@link #vergib}. */
    public String voraussichtlich(LocalDate anlegedatum, NummernKunde kunde) {
        NummernRegelWerte regel = regeln.geltende(NummernBereich.AUFTRAG);
        return fertig(regel, musterNummern.voraussichtlich(regel, tag(anlegedatum), kunde, vergebene.nach(regel)));
    }

    /**
     * Kann der Server die Nummer selbst vergeben? Für Abläufe ohne Mensch davor (digitale Annahme), die an
     * der Nummer nie scheitern dürfen: Bei {@code false} nehmen sie die mitgelieferte Nummer.
     */
    public boolean automatischMoeglich(LocalDate anlegedatum, NummernKunde kunde) {
        if (!eigenesMuster()) {
            return false;
        }
        try {
            voraussichtlich(anlegedatum, kunde);
            return true;
        } catch (ResponseStatusException e) {
            log.warn("Eigene Auftragsnummer nicht möglich, nehme die mitgelieferte: {}", e.getReason());
            return false;
        }
    }

    private static String fertig(NummernRegelWerte regel, String basis) {
        return DokumentNummern.pruefeLaenge(regel.praefix() + basis + regel.suffix());
    }

    private LocalDate tag(LocalDate anlegedatum) {
        return anlegedatum != null ? anlegedatum : LocalDate.now(clock);
    }
}
