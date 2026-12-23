package org.example.kalkulationsprogramm.service.nummern;

import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernFormat;
import org.example.kalkulationsprogramm.domain.NummernZaehlbereich;
import org.example.kalkulationsprogramm.domain.NummernZeitraum;

/**
 * Geltende (oder entworfene) Regel eines Nummernkreises, geprüft und unveränderlich. Vergabe, Vorschau
 * und Protokoll arbeiten alle damit, nie mit der Entity.
 */
public record NummernRegelWerte(NummernBereich bereich, NummernFormat format, String muster, String praefix, String suffix,
        NummernZeitraum zaehltNeu, NummernZaehlbereich zaehltJe, int ersteZahl, boolean folgedokumenteUebernehmen,
        Map<AusgangsGeschaeftsDokumentTyp, String> dokumentPraefixe) {

    /**
     * Regel, wie sie das Programm ausliefert – dieselben Werte legt V473 an. Sie ergibt exakt die Nummern
     * von vorher. Bei STANDARD steht das Muster nur als Vorschlag da, falls der Betrieb umstellt:
     * bei Aufträgen das heutige Schema aus Bausteinen.
     */
    public static NummernRegelWerte auslieferung(NummernBereich bereich) {
        return switch (bereich) {
            case AUFTRAG -> new NummernRegelWerte(bereich, NummernFormat.STANDARD, "{JJJJ}/{MM}/{KJ:3}{NR:2}", "", "",
                    NummernZeitraum.JAHR, NummernZaehlbereich.KUNDE, 0, false, Map.of());
            case DOKUMENT -> new NummernRegelWerte(bereich, NummernFormat.MUSTER, "{JJJJ}/{MM}/{NR:5}", "", "",
                    NummernZeitraum.MONAT, NummernZaehlbereich.BETRIEB, 1, false, ausgeliefertePraefixe());
            case ANFRAGE -> new NummernRegelWerte(bereich, NummernFormat.STANDARD, "{JJJJ}-{NR:4}", "AN-", "",
                    NummernZeitraum.JAHR, NummernZaehlbereich.BETRIEB, 1, false, Map.of());
        };
    }

    private static Map<AusgangsGeschaeftsDokumentTyp, String> ausgeliefertePraefixe() {
        Map<AusgangsGeschaeftsDokumentTyp, String> praefixe = new EnumMap<>(AusgangsGeschaeftsDokumentTyp.class);
        for (AusgangsGeschaeftsDokumentTyp typ : AusgangsGeschaeftsDokumentTyp.values()) {
            if (typ.hatNummernkreis()) {
                praefixe.put(typ, typ.praefix() + "-");
            }
        }
        return Collections.unmodifiableMap(praefixe);
    }

    public boolean eigenesMuster() {
        return format == NummernFormat.MUSTER;
    }

    public NummernMuster zerlegtesMuster() {
        return NummernMuster.von(muster);
    }

    public boolean zaehltJeKunde() {
        return zaehltJe == NummernZaehlbereich.KUNDE;
    }

    /** Präfix eines Dokumenttyps; leer, wenn keiner gepflegt ist. */
    public String praefix(AusgangsGeschaeftsDokumentTyp typ) {
        return dokumentPraefixe.getOrDefault(typ, "");
    }

    /** Schlüssel des Zeitraums, in dem gezählt wird: „“, „2026“ oder „2026/12“. */
    public String zeitraum(LocalDate tag) {
        return switch (zaehltNeu) {
            case NIE -> "";
            case JAHR -> "%04d".formatted(tag.getYear());
            case MONAT -> "%04d/%02d".formatted(tag.getYear(), tag.getMonthValue());
        };
    }
}
