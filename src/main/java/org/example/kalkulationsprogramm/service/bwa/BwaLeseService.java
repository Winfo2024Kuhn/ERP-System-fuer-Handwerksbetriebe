package org.example.kalkulationsprogramm.service.bwa;

import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaHerkunft;
import org.example.kalkulationsprogramm.domain.BwaKontenrahmen;
import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.BwaLeseQuelle;
import org.example.kalkulationsprogramm.domain.BwaLeseStatus;
import org.example.kalkulationsprogramm.domain.BwaPosition;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.service.bwa.SummenSaldenTextLeser.Ergebnis;
import org.example.kalkulationsprogramm.service.bwa.SummenSaldenTextLeser.Zeile;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Liest die Kostenzeilen einer BWA-Datei und übernimmt sie in die {@link BwaUpload}
 * (Fachregel 6 in {@code docs/stundensatz-rechner-api.md}):
 * <ol>
 *   <li>{@code LOKAL}: PDF-Text mit PDFBox auf dem eigenen Server ({@link PdfLayoutText},
 *       {@link SummenSaldenTextLeser}) – nichts verlässt den Server.</li>
 *   <li>{@code KI}: nur wenn lokal keine verwertbare Zeile herauskam, der Aufrufer KI erlaubt
 *       (nie im Altbestands-Nachlauf) und der Admin {@link KiFunktion#BWA_AUSLESEN} eingeschaltet hat.</li>
 *   <li>Sonst bleibt die BWA {@link BwaLeseStatus#NICHT_GELESEN}; der Nutzer tippt die Zeilen ein.</li>
 * </ol>
 * Gespeichert werden nur Konten mit {@link BwaKostengruppe} ({@link KontenrahmenZuordnung});
 * Lohn-, Privat-, Erlös- und Materialzeilen werden verworfen. Neu lesen ersetzt nur gelesene,
 * nicht von Hand geänderte Zeilen; ein Konto, das als Handzeile schon dasteht, kommt nicht doppelt.
 * Eine Auswertung (Vorjahresvergleich, Kurzbericht) zählt nicht und geht nie an die KI; aus ihr wird
 * nur das „Ergebnis vor Steuern“ seit Jahresbeginn gelesen ({@link BwaErgebnisLeser}), sonst {@code null}.
 * Ins Log kommen nur ID und Zähler, keine Beträge und keine Kontenzeilen.
 */
@Slf4j
@Service
public class BwaLeseService {

    static final int MAX_BEZEICHNUNG = 200;

    /** Monat und Jahr, wie sie im Dokument stehen; je {@code null}, wenn nicht erkannt. */
    public record Kopfdaten(Integer jahr, Integer monat) {
        static final Kopfdaten LEER = new Kopfdaten(null, null);
    }

    private final KiDienst kiDienst;
    private final BwaKiLeser kiLeser;
    private final Clock uhr;
    private final Function<byte[], String> textAusPdf;

    @Autowired
    public BwaLeseService(KiDienst kiDienst, BwaKiLeser kiLeser) {
        this(kiDienst, kiLeser, Clock.systemDefaultZone(), PdfLayoutText::lies);
    }

    BwaLeseService(KiDienst kiDienst, BwaKiLeser kiLeser, Clock uhr, Function<byte[], String> textAusPdf) {
        this.kiDienst = kiDienst;
        this.kiLeser = kiLeser;
        this.uhr = uhr;
        this.textAusPdf = textAusPdf;
    }

    /**
     * Liest die Datei und schreibt Art, Kontenrahmen, Lesestand und Zeilen in {@code bwa}
     * (speichern muss der Aufrufer). Jahr und Monat setzt der Aufrufer selbst aus dem Ergebnis.
     *
     * @param pdf         Inhalt der PDF, {@code null} bei einer von Hand angelegten BWA
     * @param kiErlaubt   {@code false} im Altbestands-Nachlauf: dort nie KI
     */
    public Kopfdaten lies(BwaUpload bwa, byte[] pdf, boolean kiErlaubt) {
        bwa.setAnalyseDatum(LocalDateTime.now(uhr));
        String text = pdf == null ? "" : textAusPdf.apply(pdf);
        Ergebnis lokal = SummenSaldenTextLeser.lies(text);
        if (bwa.getDokumentArt() == null || bwa.getDokumentArt() == BwaDokumentArt.UNBEKANNT) {
            bwa.setDokumentArt(lokal.dokumentArt() != BwaDokumentArt.UNBEKANNT
                    ? lokal.dokumentArt()
                    : SummenSaldenTextLeser.artAusDateiname(bwa.getOriginalDateiname()));
        }
        bwa.setKontenrahmen(lokal.kontenrahmen());
        bwa.setErgebnisVorSteuernKumuliert(bwa.getDokumentArt() == BwaDokumentArt.AUSWERTUNG
                ? BwaErgebnisLeser.ergebnisVorSteuernKumuliert(text)
                : null);
        if (bwa.getDokumentArt() == BwaDokumentArt.AUSWERTUNG) {
            boolean erkannt = lokal.dokumentArt() == BwaDokumentArt.AUSWERTUNG;
            setzeStand(bwa, erkannt ? BwaLeseQuelle.LOKAL : null);
            log.info("[BWA] {} ist eine Auswertung und zählt nicht für den Stundensatz", bwa.getId());
            return kopf(lokal);
        }

        List<BwaPosition> gelesen = positionen(bwa, lokal, BwaLeseQuelle.LOKAL);
        BwaLeseQuelle quelle = BwaLeseQuelle.LOKAL;
        Ergebnis genutzt = lokal;
        if (gelesen.isEmpty() && pdf != null && kiErlaubt && kiDienst.verfuegbar(KiFunktion.BWA_AUSLESEN)) {
            Optional<Ergebnis> ki = kiLeser.lies(pdf);
            if (ki.isPresent()) {
                genutzt = mitLokalemRahmen(ki.get(), lokal);
                bwa.setKontenrahmen(genutzt.kontenrahmen());
                gelesen = positionen(bwa, genutzt, BwaLeseQuelle.KI);
                quelle = BwaLeseQuelle.KI;
            }
        }
        int uebernommen = ersetzeGeleseneZeilen(bwa, gelesen);
        setzeStand(bwa, gelesen.isEmpty() ? null : quelle);
        log.info("[BWA] {} gelesen: {} Zeilen übernommen ({})", bwa.getId(), uebernommen,
                gelesen.isEmpty() ? "nichts gefunden" : quelle);
        return kopf(genutzt);
    }

    private static Kopfdaten kopf(Ergebnis ergebnis) {
        return ergebnis == null ? Kopfdaten.LEER : new Kopfdaten(ergebnis.jahr(), ergebnis.monat());
    }

    /** Kennt die KI den Kontenrahmen nicht, gilt der lokal erkannte. */
    private static Ergebnis mitLokalemRahmen(Ergebnis ki, Ergebnis lokal) {
        if (ki.kontenrahmen() != BwaKontenrahmen.UNBEKANNT) {
            return ki;
        }
        return new Ergebnis(ki.dokumentArt(), lokal.kontenrahmen(), ki.jahr(), ki.monat(), false, ki.zeilen());
    }

    private static void setzeStand(BwaUpload bwa, BwaLeseQuelle quelle) {
        if (quelle != null) {
            bwa.setLeseStatus(BwaLeseStatus.GELESEN);
            bwa.setLeseQuelle(quelle);
            return;
        }
        bwa.setLeseStatus(BwaLeseStatus.NICHT_GELESEN);
        bwa.setLeseQuelle(bwa.getHerkunft() == BwaHerkunft.HAND ? BwaLeseQuelle.HAND : null);
    }

    /** Nur Zeilen der laufenden Kosten – alles ohne Kostengruppe wird hier verworfen. */
    private static List<BwaPosition> positionen(BwaUpload bwa, Ergebnis ergebnis, BwaLeseQuelle quelle) {
        List<BwaPosition> positionen = new ArrayList<>();
        for (Zeile zeile : ergebnis.zeilen()) {
            Optional<BwaKostengruppe> gruppe = KontenrahmenZuordnung.kostengruppe(zeile.konto(), ergebnis.kontenrahmen());
            if (gruppe.isEmpty() || (zeile.betragMonat() == null && zeile.betragKumuliert() == null)) {
                continue;
            }
            BwaPosition p = new BwaPosition();
            p.setBwaUpload(bwa);
            p.setKontonummer(zeile.konto().strip());
            p.setBezeichnung(bezeichnung(zeile));
            p.setBetragMonat(zeile.betragMonat());
            p.setBetragKumuliert(zeile.betragKumuliert());
            p.setKostengruppe(gruppe.get());
            p.setQuelle(quelle);
            p.setManuellGeaendert(false);
            positionen.add(p);
        }
        return positionen;
    }

    private static String bezeichnung(Zeile zeile) {
        String text = zeile.bezeichnung() == null || zeile.bezeichnung().isBlank()
                ? "Konto " + zeile.konto().strip()
                : zeile.bezeichnung().strip();
        return text.length() > MAX_BEZEICHNUNG ? text.substring(0, MAX_BEZEICHNUNG) : text;
    }

    /**
     * Entfernt gelesene, nicht geänderte Zeilen und hängt die neuen an. Konten, die als Hand- oder
     * geänderte Zeile bleiben, kommen nicht doppelt. Liefert die Zahl der angehängten Zeilen.
     */
    private static int ersetzeGeleseneZeilen(BwaUpload bwa, List<BwaPosition> neu) {
        bwa.getPositionen().removeIf(p -> p.getQuelle() != BwaLeseQuelle.HAND && !p.isManuellGeaendert());
        Set<String> bleibend = new HashSet<>();
        for (BwaPosition p : bwa.getPositionen()) {
            if (p.getKontonummer() != null && !p.getKontonummer().isBlank()) {
                bleibend.add(p.getKontonummer().strip());
            }
        }
        int angehaengt = 0;
        for (BwaPosition p : neu) {
            if (bleibend.add(p.getKontonummer())) {
                bwa.getPositionen().add(p);
                angehaengt++;
            }
        }
        return angehaengt;
    }
}
