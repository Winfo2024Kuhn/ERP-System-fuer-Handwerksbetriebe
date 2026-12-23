package org.example.kalkulationsprogramm.service.nummern;

import java.time.LocalDate;
import java.util.Optional;
import java.util.function.Predicate;

import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernZaehler;
import org.example.kalkulationsprogramm.repository.NummernZaehlerRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Vergibt die nächste freie Zahl eines Nummernkreises mit eigenem Muster – gemeinsam für Aufträge,
 * Dokumente und Anfragen. Geliefert wird immer das ausgefüllte Muster ohne Präfix und Suffix („Basis“).
 *
 * <p>Der Zähler ist bis zum Ende der Transaktion gesperrt, die auch den Auftrag bzw. das Dokument
 * speichert: Bricht sie ab, ist auch die Zahl nicht verbraucht. Kein eigenes {@code @Transactional},
 * damit ein abgefangener Fehler (Webseiten-Formular) die Transaktion nicht unbrauchbar macht.</p>
 */
@Component
@RequiredArgsConstructor
class MusterNummern {

    /** So viele belegte Zahlen werden übersprungen, bevor eine Meldung kommt statt einer endlosen Suche. */
    static final int MAX_VERSUCHE = 10_000;

    private final NummernZaehlerRepository zaehlerRepository;
    private final KundenzahlImJahr kundenzahlen;
    private final AuftragsnummernBestand auftragsbestand;

    /**
     * Verbraucht die nächste freie Zahl.
     *
     * @param kunde  darf fehlen, wenn das Muster keinen Kunden braucht
     * @param belegt sagt zu einer Basis, ob die fertige Nummer schon vergeben ist
     */
    String vergib(NummernRegelWerte regel, LocalDate tag, NummernKunde kunde, Predicate<String> belegt) {
        NummernMuster muster = regel.zerlegtesMuster();
        String kundennummer = kundennummer(muster, regel, kunde);
        long kundenzahl = muster.hatKundeImJahr() ? kundenzahlen.vergib(regel.bereich(), tag.getYear(), kunde.id()) : 0;
        NummernZaehler zaehler = zaehlerRepository.sperreOderLegeAn(regel.bereich(), regel.zeitraum(tag),
                zaehlerKunde(regel, kunde), regel.ersteZahl());
        long start = Math.max(zaehler.getNaechste(), mindestens(regel, muster, tag, kunde));
        Treffer treffer = sucheFreie(muster, new NummernWerte(tag, kundennummer, kundenzahl, start), belegt)
                .orElseThrow(MusterNummern::nichtsFrei);
        zaehler.setNaechste(treffer.zahl() + 1);
        zaehler.setHoechsteVergebene(zaehler.getHoechsteVergebene() == null ? treffer.zahl()
                : Math.max(zaehler.getHoechsteVergebene(), treffer.zahl()));
        zaehlerRepository.save(zaehler);
        return treffer.basis();
    }

    /** Dieselbe Basis, ohne etwas zu verbrauchen. Bis zum Speichern kann ein anderer schneller sein. */
    String voraussichtlich(NummernRegelWerte regel, LocalDate tag, NummernKunde kunde, Predicate<String> belegt) {
        NummernMuster muster = regel.zerlegtesMuster();
        String kundennummer = kundennummer(muster, regel, kunde);
        long kundenzahl = muster.hatKundeImJahr()
                ? kundenzahlen.voraussichtlich(regel.bereich(), tag.getYear(), kunde.id()) : 0;
        long start = Math.max(naechsteLautZaehler(regel, tag, zaehlerKunde(regel, kunde)),
                mindestens(regel, muster, tag, kunde));
        return sucheFreie(muster, new NummernWerte(tag, kundennummer, kundenzahl, start), belegt)
                .orElseThrow(MusterNummern::nichtsFrei).basis();
    }

    /** Erste freie Zahl ab {@code werte.zahl()}; leer, wenn {@link #MAX_VERSUCHE} Zahlen am Stück belegt sind. */
    Optional<Treffer> sucheFreie(NummernMuster muster, NummernWerte werte, Predicate<String> belegt) {
        for (long zahl = werte.zahl(); zahl < werte.zahl() + MAX_VERSUCHE; zahl++) {
            String basis = muster.fuelle(new NummernWerte(werte.tag(), werte.kundennummer(), werte.kundenzahl(), zahl));
            if (!belegt.test(basis)) {
                return Optional.of(new Treffer(zahl, basis));
            }
        }
        return Optional.empty();
    }

    private static ResponseStatusException nichtsFrei() {
        return NummernFehler.meldung("Es ist keine freie Nummer zu finden. Bitte lege unter Einstellungen → Nummern für Belege "
                + "eine höhere nächste Nummer fest.");
    }

    long naechsteLautZaehler(NummernRegelWerte regel, LocalDate tag, long kundeId) {
        return zaehlerRepository.findeStand(regel.bereich(), regel.zeitraum(tag), kundeId)
                .map(NummernZaehlerRepository.Stand::naechste).orElse((long) regel.ersteZahl());
    }

    record Treffer(long zahl, String basis) {
    }

    private static long zaehlerKunde(NummernRegelWerte regel, NummernKunde kunde) {
        return regel.zaehltJeKunde() ? kunde.id() : NummernZaehler.GANZER_BETRIEB;
    }

    /** Bei Aufträgen mit {KJ} geht es hinter der höchsten vorhandenen Auftragsnummer des Kunden weiter. */
    private long mindestens(NummernRegelWerte regel, NummernMuster muster, LocalDate tag, NummernKunde kunde) {
        if (regel.bereich() != NummernBereich.AUFTRAG || !muster.hatKundeImJahr()) {
            return 0;
        }
        return AuftragsnummernBestand.stand(auftragsbestand.nummernDesKunden(kunde.id(), tag.getYear()))
                .map(stand -> stand.hoechsterAuftrag() + 1L).orElse(0L);
    }

    private static String kundennummer(NummernMuster muster, NummernRegelWerte regel, NummernKunde kunde) {
        if (!muster.brauchtKunde() && !regel.zaehltJeKunde()) {
            return null;
        }
        if (kunde == null) {
            throw NummernFehler.kundeFehlt();
        }
        if (!muster.hatKundennummer()) {
            return null;
        }
        String kundennummer = NummernZeichen.bereinigt(kunde.kundennummer());
        if (kundennummer.isEmpty()) {
            throw NummernFehler.meldung(NummernFehler.KUNDENNUMMER_FEHLT);
        }
        return kundennummer;
    }
}
