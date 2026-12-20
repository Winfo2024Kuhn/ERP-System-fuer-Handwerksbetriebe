package org.example.kalkulationsprogramm.service.preisuebernahme;

import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.PreisQuelle;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.PreisUebernahmeBelegRepository;
import org.example.kalkulationsprogramm.service.PreisUebernahmeService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Uebernimmt die Preise eines <b>gespeicherten</b> Belegs aus seinen Positionen
 * ({@code lieferant_dokument_position}) - ohne neue Analyse, ohne KI. Fuer den einmaligen
 * {@link PreisUebernahmeNachlauf} und fuer die {@link ArtikelnummerZuordnung}.
 *
 * <p><b>Welcher Typ zaehlt.</b> Bei KI-Belegen der gespeicherte {@code lieferant_dokument.typ} (der KI-Typ).
 * Bei ZUGFeRD/XML ({@code datenquelle}) kann der gespeicherte Typ aus dem Dateinamen geraten sein; dort
 * zaehlt deshalb nur der TypeCode, den die gespeicherte Datei selbst ausweist ({@link AusgewiesenerBelegTyp}) -
 * dieselbe Regel wie beim ersten Einlesen. Fehlt die Datei oder nennt sie keinen Typ, wird der Beleg
 * uebersprungen. Welche Quelle daraus wird, entscheidet {@link PreisQuellen}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BelegPreisUebernahme {

    private static final PreisUebernahmeService.Ergebnis NICHTS = new PreisUebernahmeService.Ergebnis(0, 0);

    private final LieferantDokumentRepository dokumente;
    private final PreisUebernahmeBelegRepository belege;
    private final PreisUebernahmeService preisUebernahmeService;
    private final AusgewiesenerBelegTyp ausgewiesenerTyp;

    /**
     * Ein gespeicherter Beleg, bereit fuer die Preisuebernahme.
     *
     * @param positionen nur Warenpositionen (bei {@code schluessel} nur die mit dieser Nummer)
     */
    public record Beleg(Lieferanten lieferant, LieferantDokumentTyp typ, PreisQuelle quelle, Date datum,
            String belegnummer, List<PreisUebernahmeService.Position> positionen) {
    }

    /**
     * Uebernimmt die Preise des Belegs in der laufenden Transaktion (oder in einer eigenen, wenn keine
     * laeuft - so der Nachlauf, je Beleg eine).
     *
     * @param schluessel nur Positionen mit dieser Artikelnummer (getrimmt, Grossbuchstaben);
     *                   {@code null} = alle Warenpositionen
     */
    @Transactional
    public PreisUebernahmeService.Ergebnis uebernimm(Long dokumentId, String schluessel) {
        return lade(dokumentId, schluessel)
                .map(b -> preisUebernahmeService.uebernehmePreise(b.lieferant(), b.quelle(), b.datum(),
                        b.belegnummer(), b.positionen()))
                .orElse(NICHTS);
    }

    /**
     * Liest den Beleg in der laufenden Transaktion.
     *
     * @return der Beleg, oder leer, wenn es ihn nicht gibt oder sein Typ keinen Preis liefern darf
     */
    @Transactional
    public Optional<Beleg> lade(Long dokumentId, String schluessel) {
        LieferantDokument dokument = dokumente.findById(dokumentId).orElse(null);
        if (dokument == null || dokument.getGeschaeftsdaten() == null || dokument.getLieferant() == null) {
            return Optional.empty();
        }
        LieferantDokumentTyp typ = preisTyp(dokument);
        PreisQuelle quelle = PreisQuellen.fuer(typ);
        if (quelle == null) {
            return Optional.empty();
        }
        List<PreisUebernahmeService.Position> positionen = PreisPositionen
                .ausGespeicherten(belege.findePositionen(dokumentId)).stream()
                .filter(p -> schluessel == null || schluessel.equals(schluessel(p.externeArtikelnummer())))
                .toList();
        LieferantGeschaeftsdokument gd = dokument.getGeschaeftsdaten();
        return Optional.of(new Beleg(dokument.getLieferant(), typ, quelle,
                PreisUebernahmeNachBelegSpeichern.alsDatum(gd.getDokumentDatum()), gd.getDokumentNummer(),
                positionen));
    }

    /**
     * KI-Belege: der gespeicherte Typ (der KI-Typ). ZUGFeRD/XML: nur der Typ, den die gespeicherte Datei
     * ausweist; ohne Datei oder TypeCode keiner (Beleg wird übersprungen).
     */
    private LieferantDokumentTyp preisTyp(LieferantDokument dokument) {
        String datenquelle = dokument.getGeschaeftsdaten().getDatenquelle();
        if (!"ZUGFERD".equals(datenquelle) && !"XML".equals(datenquelle)) {
            return dokument.getTyp();
        }
        LieferantDokumentTyp ausgewiesen = ausgewiesenerTyp.lese(dokument).orElse(null);
        if (ausgewiesen == null) {
            log.info("[Preis] Beleg {} übersprungen: Datei weist keinen Belegtyp aus oder fehlt", dokument.getId());
        }
        return ausgewiesen;
    }

    /** Artikelnummer getrimmt und in Grossbuchstaben - derselbe Schluessel wie im {@link PreisUebernahmeService}. */
    public static String schluessel(String nummer) {
        return nummer == null ? null : nummer.trim().toUpperCase(Locale.ROOT);
    }
}
