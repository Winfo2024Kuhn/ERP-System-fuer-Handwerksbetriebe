package org.example.kalkulationsprogramm.service.nummern;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.repository.NummernKundenzahlRepository;
import org.example.kalkulationsprogramm.repository.NummernZaehlerRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Mitgelieferte Auftragsnummer {@code JJJJ/MM/NNNCC}, wenn der Betrieb kein eigenes Muster eingestellt hat.
 * <ul>
 *   <li>NNN – Kunde im Jahr (001–999): Der erste Auftrag eines Kunden im Jahr bekommt die nächste freie
 *       Zahl, Folgeaufträge behalten sie.</li>
 *   <li>CC – laufender Auftrag dieses Kunden im Jahr (00–99).</li>
 * </ul>
 * Beispiele: Kunde A im Januar 2026 → {@code 2026/01/00100}, sein zweiter im Mai → {@code 2026/05/00101},
 * Kunde B im Mai → {@code 2026/05/00200}.
 *
 * <p>Ohne Kunden, bei Überlauf (NNN &gt; 999, CC &gt; 99) oder wenn die Nummer schon vergeben ist, zählt
 * sie einfach hinter der höchsten Nummer des Monats weiter.</p>
 *
 * <p>Quelle sind die vorhandenen Auftragsnummern. Hatte der Betrieb zwischendurch ein eigenes Muster mit
 * {KJ}, gelten zusätzlich die dabei vergebenen Zahlen – so behält auch beim Zurückwechseln jeder Kunde
 * seine Zahl. Ohne solche Einträge ist das Ergebnis genau das von vorher.</p>
 */
@Component
@RequiredArgsConstructor
public class StandardAuftragsnummer {

    private final ProjektRepository projektRepository;
    private final AuftragsnummernBestand bestand;
    private final NummernKundenzahlRepository kundenzahlRepository;
    private final NummernZaehlerRepository zaehlerRepository;

    /**
     * Nummer samt Herleitung, damit der Anlege-Dialog erklären kann, warum sie so lautet.
     *
     * @param kundenLogik      {@code true} beim Schema {@code JJJJ/MM/NNNCC}, {@code false} bei der rein
     *                         fortlaufenden Nummer
     * @param neuerKundeImJahr {@code true}, wenn der Kunde in diesem Jahr noch keinen Auftrag hatte
     * @param kundenSlot       NNN, {@code 0} ohne Kundenlogik
     * @param auftragImJahr    der wievielte Auftrag des Kunden im Jahr (1-basiert), {@code 0} ohne Kundenlogik
     */
    public record Vorschlag(String auftragsnummer, boolean kundenLogik, boolean neuerKundeImJahr, int kundenSlot,
            int auftragImJahr) {

        static Vorschlag fortlaufend(String auftragsnummer) {
            return new Vorschlag(auftragsnummer, false, false, 0, 0);
        }
    }

    /** @param kundeId {@code null} = ohne Kunden, dann rein fortlaufend */
    public Vorschlag ermittle(LocalDate tag, Long kundeId) {
        if (kundeId == null) {
            return Vorschlag.fortlaufend(fortlaufend(tag));
        }
        int jahr = tag.getYear();
        List<String> auftraege = bestand.nummernDesKunden(kundeId, jahr);
        Optional<AuftragsnummernBestand.Stand> stand = AuftragsnummernBestand.stand(auftraege);
        Optional<Long> gemerkteZahl = kundenzahlRepository.findeZahl(NummernBereich.AUFTRAG, jahr, kundeId);

        long kundenzahl;
        long auftrag;
        boolean neuerKunde = auftraege.isEmpty() && gemerkteZahl.isEmpty();
        if (neuerKunde) {
            kundenzahl = Math.max(bestand.hoechsteKundenzahl(jahr),
                    kundenzahlRepository.findeHoechste(NummernBereich.AUFTRAG, jahr).orElse(0L)) + 1;
            auftrag = 0;
        } else if (stand.isEmpty() && gemerkteZahl.isEmpty()) {
            return Vorschlag.fortlaufend(fortlaufend(tag));
        } else {
            kundenzahl = stand.map(s -> (long) s.kundenzahl()).orElseGet(gemerkteZahl::get);
            auftrag = Math.max(stand.map(s -> s.hoechsterAuftrag() + 1L).orElse(0L),
                    gemerkteZahl.isEmpty() ? 0L : gezaehlteAuftraege(jahr, kundeId));
        }
        if (kundenzahl > 999 || auftrag > 99) {
            return Vorschlag.fortlaufend(fortlaufend(tag));
        }
        String nummer = "%s%03d%02d".formatted(monat(tag), kundenzahl, auftrag);
        if (projektRepository.existsByAuftragsnummer(nummer)) {
            // Gleichzeitig angelegt oder alte Nummer im Weg
            return Vorschlag.fortlaufend(fortlaufend(tag));
        }
        return new Vorschlag(nummer, true, neuerKunde, (int) kundenzahl, (int) auftrag + 1);
    }

    private long gezaehlteAuftraege(int jahr, long kundeId) {
        return zaehlerRepository.findeStand(NummernBereich.AUFTRAG, "%04d".formatted(jahr), kundeId)
                .map(NummernZaehlerRepository.Stand::naechste).orElse(0L);
    }

    /** Höchste Nummer des Monats plus eins; belegte Nummern werden übersprungen. */
    private String fortlaufend(LocalDate tag) {
        String monat = monat(tag);
        List<String> vorhandene = projektRepository.findAuftragsnummernByPrefix(monat);
        long zahl = vorhandene.isEmpty() ? 1 : zahlHinter(monat, vorhandene.getFirst()) + 1;
        String nummer = "%s%05d".formatted(monat, zahl);
        while (projektRepository.existsByAuftragsnummer(nummer)) {
            zahl++;
            nummer = "%s%05d".formatted(monat, zahl);
        }
        return nummer;
    }

    private static long zahlHinter(String monat, String nummer) {
        try {
            return Long.parseLong(nummer.substring(monat.length()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String monat(LocalDate tag) {
        return "%d/%02d/".formatted(tag.getYear(), tag.getMonthValue());
    }
}
