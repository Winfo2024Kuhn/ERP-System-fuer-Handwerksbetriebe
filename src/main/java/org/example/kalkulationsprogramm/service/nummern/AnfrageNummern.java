package org.example.kalkulationsprogramm.service.nummern;

import java.time.Clock;
import java.time.LocalDate;
import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Eigene Nummer neuer Anfragen. Ausgeliefert bekommen Anfragen keine Nummer; erst mit eigenem Muster
 * vergibt der Server beim Anlegen eine. Bestehende Anfragen bleiben ohne. Jahr und Monat kommen aus dem
 * Anlagedatum. {@link #vergib} läuft in der Transaktion, die die Anfrage speichert.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnfrageNummern {

    private final NummernRegeln regeln;
    private final MusterNummern musterNummern;
    private final VergebeneNummern vergebene;
    private final AnfrageRepository anfrageRepository;
    private final Clock clock;

    /**
     * Setzt die Anfragenummer, falls eingestellt. Kunde und Anlagedatum müssen vorher gesetzt sein.
     *
     * @throws ResponseStatusException 400 mit Klartext, z. B. wenn das Muster einen Kunden braucht
     */
    public void vergib(Anfrage anfrage) {
        NummernRegelWerte regel = regeln.geltende(NummernBereich.ANFRAGE);
        if (!regel.eigenesMuster()) {
            return;
        }
        LocalDate tag = anfrage.getAnlegedatum() != null ? anfrage.getAnlegedatum() : LocalDate.now(clock);
        String basis = musterNummern.vergib(regel, tag, NummernKunde.von(anfrage.getKunde()), vergebene.nach(regel));
        anfrage.setAnfragenummer(DokumentNummern.pruefeLaenge(regel.praefix() + basis + regel.suffix()));
    }

    /**
     * Speichert eine neue Anfrage samt Nummer in einer Transaktion: Scheitert das Speichern, ist auch die
     * Nummer nicht verbraucht.
     *
     * @param dateienAblegen läuft erst, wenn die Nummer feststeht: Ist keine möglich, bleibt so keine Datei
     *                       ohne Anfrage liegen
     */
    @Transactional
    public Anfrage speichereMitNummer(Anfrage anfrage, Consumer<Anfrage> dateienAblegen) {
        vergib(anfrage);
        dateienAblegen.accept(anfrage);
        return anfrageRepository.save(anfrage);
    }

    /**
     * Wie {@link #vergib(Anfrage)}, aber ohne je zu scheitern: Eine Anfrage vom Webseiten-Formular darf
     * nicht verloren gehen, nur weil keine Nummer möglich ist. Dann bleibt sie ohne Nummer.
     */
    public void vergibWennMoeglich(Anfrage anfrage) {
        try {
            vergib(anfrage);
        } catch (ResponseStatusException e) {
            log.warn("Anfrage ohne eigene Nummer gespeichert: {}", e.getReason());
        }
    }
}
