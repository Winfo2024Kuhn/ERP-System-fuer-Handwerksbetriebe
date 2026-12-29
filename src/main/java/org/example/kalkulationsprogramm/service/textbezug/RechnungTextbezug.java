package org.example.kalkulationsprogramm.service.textbezug;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.repository.TextbezugRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.pdf.PdfText;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.extern.slf4j.Slf4j;

/**
 * Hängt E-Rechnungen an die Auftragsbestätigungen und Lieferscheine, deren Nummer nur im sichtbaren
 * PDF-Text steht („Ursprünglicher Auftrag AU-2026-1234“) und nicht in den eingebetteten Daten.
 *
 * <p>Ablauf je Rechnung: kurz laden → PDF lesen ohne offene Transaktion → in neuer Transaktion alles
 * frisch laden, noch einmal prüfen ({@link TextbezugAuswahl}) und verknüpfen. Hat inzwischen jemand das
 * Paar von Hand gelöst oder Typ, Lieferant oder Nummer geändert, gilt das. Eigene Transaktionen, weil der
 * Aufruf nach dem Commit eines anderen Speicherns kommt.
 *
 * <p>Keine KI, keine Verbindung nach außen. Geloggt werden nur IDs.
 */
@Service
@Slf4j
public class RechnungTextbezug {

    /**
     * Sammelrechnungen nennen ihre Lieferscheine auch auf den hinteren Seiten; 50 Seiten decken sie ab,
     * ohne dass ein angehängter Katalog den Hintergrund lange beschäftigt.
     */
    static final int MAX_SEITEN = 50;
    static final long MAX_PDF_BYTES = 30L * 1024 * 1024;
    private static final int BLOCK = 50;
    private static final int VERSUCHE = 3;

    private final LieferantDokumentRepository dokumentRepository;
    private final TextbezugRepository textbezugRepository;
    private final LieferantDokumentVerknuepfungSperreRepository sperreRepository;
    private final LieferantDokumentDateiService dateiService;
    private final TextbezugAuswahl auswahl;
    private final TransactionTemplate neueTransaktion;

    public RechnungTextbezug(LieferantDokumentRepository dokumentRepository, TextbezugRepository textbezugRepository,
            LieferantDokumentVerknuepfungSperreRepository sperreRepository, LieferantDokumentDateiService dateiService,
            TextbezugAuswahl auswahl, PlatformTransactionManager transactionManager) {
        this.dokumentRepository = dokumentRepository;
        this.textbezugRepository = textbezugRepository;
        this.sperreRepository = sperreRepository;
        this.dateiService = dateiService;
        this.auswahl = auswahl;
        this.neueTransaktion = new TransactionTemplate(transactionManager);
        this.neueTransaktion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Was zum Lesen nötig ist: das PDF ({@code null}, wenn es fehlt), die eigene Nummer und die Nummern, nach denen es sich lohnt. */
    private record Vorbereitung(Path pdf, String eigeneNummer, List<String> gesucht) {
    }

    /** Eine neue AB/ein neuer Lieferschein, auf den E-Rechnungen im Zeitraum warten könnten. */
    private record Bestellbeleg(Long id, Long lieferantId, LocalDate datum) {
    }

    /**
     * E-Rechnung: sucht ihre Vorgänger. Auftragsbestätigung oder Lieferschein: prüft die E-Rechnungen
     * desselben Lieferanten im Rechnungsfenster, die noch nicht mit ihm verknüpft sind. Sonst nichts.
     */
    public void pruefe(Long dokumentId) {
        Bestellbeleg beleg = neueTransaktion.execute(status -> dokumentRepository.findById(dokumentId)
                .flatMap(RechnungTextbezug::alsBestellbeleg).orElse(null));
        if (beleg == null) {
            pruefeRechnung(dokumentId);
        } else {
            pruefeRechnungenZu(beleg);
        }
    }

    /** Alle E-Rechnungen des Lieferanten, nach dem Neu-Verknüpfen von Hand. */
    public void pruefeLieferant(Long lieferantId) {
        pruefeBlockweise((nachId, block) -> textbezugRepository.findeERechnungen(lieferantId, nachId, block));
    }

    private static Optional<Bestellbeleg> alsBestellbeleg(LieferantDokument d) {
        if (!TextbezugAuswahl.istBestellbeleg(d) || d.getLieferant() == null || d.getGeschaeftsdaten() == null
                || d.getGeschaeftsdaten().getDokumentDatum() == null
                || !BelegnummerImText.istTrennscharf(d.getGeschaeftsdaten().getDokumentNummer())) {
            return Optional.empty();
        }
        return Optional.of(new Bestellbeleg(d.getId(), d.getLieferant().getId(),
                d.getGeschaeftsdaten().getDokumentDatum()));
    }

    private void pruefeRechnungenZu(Bestellbeleg beleg) {
        LocalDate von = beleg.datum().minusDays(LieferantDokumentAbgleich.TAGE_RECHNUNG_VORHER);
        LocalDate bis = beleg.datum().plusDays(LieferantDokumentAbgleich.TAGE_RECHNUNG_NACHHER);
        pruefeBlockweise((nachId, block) -> textbezugRepository.findeERechnungenOhneVorgaenger(beleg.id(),
                beleg.lieferantId(), von, bis, nachId, block));
    }

    /** @param naechste liefert zur letzten ID den nächsten Block; leer = fertig */
    private void pruefeBlockweise(BiFunction<Long, Pageable, List<Long>> naechste) {
        List<Long> rechnungen = naechste.apply(0L, PageRequest.of(0, BLOCK));
        while (!rechnungen.isEmpty()) {
            for (Long rechnungId : rechnungen) {
                try {
                    pruefeRechnung(rechnungId);
                } catch (RuntimeException e) {
                    // Eine Rechnung hält die übrigen nicht auf
                    log.warn("[Textbezug] Rechnung {} nicht geprüft: {}", rechnungId, e.getClass().getSimpleName());
                }
            }
            rechnungen = naechste.apply(rechnungen.getLast(), PageRequest.of(0, BLOCK));
        }
    }

    /**
     * Sucht im PDF-Text dieser E-Rechnung nach noch nicht verknüpften Belegen.
     *
     * @throws RuntimeException bei technischen Fehlern (Datenbank); ein fehlendes oder defektes PDF ist keiner
     */
    Pruefung pruefeRechnung(Long rechnungId) {
        Vorbereitung vorbereitung = neueTransaktion.execute(
                status -> dokumentRepository.findById(rechnungId).map(this::bereiteVor).orElse(null));
        if (vorbereitung == null) {
            return Pruefung.NICHTS_ZU_SUCHEN;
        }
        if (vorbereitung.pdf() == null) {
            return Pruefung.DATEI_FEHLT;
        }
        Optional<String> text = PdfText.lies(vorbereitung.pdf(), MAX_SEITEN, MAX_PDF_BYTES);
        if (text.isEmpty()) {
            return Pruefung.NICHT_LESBAR;
        }
        BelegnummerImText suche = new BelegnummerImText(text.get(), vorbereitung.eigeneNummer());
        if (vorbereitung.gesucht().stream().noneMatch(suche::nennt)) {
            return Pruefung.OFFEN;
        }
        return verknuepfeMitWiederholung(rechnungId, text.get()) ? Pruefung.ZUGEORDNET : Pruefung.OFFEN;
    }

    /** @return {@code null}, wenn es nichts zu suchen gibt – dann wird das PDF nicht geöffnet */
    private Vorbereitung bereiteVor(LieferantDokument rechnung) {
        if (!TextbezugAuswahl.istERechnungMitPdf(rechnung)
                || rechnung.getGeschaeftsdaten().getDokumentDatum() == null) {
            return null;
        }
        LocalDate datum = rechnung.getGeschaeftsdaten().getDokumentDatum();
        List<String> gesucht = textbezugRepository.findeOffeneVorgaengerNummern(rechnung.getId(),
                rechnung.getLieferant().getId(), datum.minusDays(LieferantDokumentAbgleich.TAGE_RECHNUNG_NACHHER),
                datum.plusDays(LieferantDokumentAbgleich.TAGE_RECHNUNG_VORHER)).stream()
                .filter(BelegnummerImText::istTrennscharf).toList();
        if (gesucht.isEmpty()) {
            return null;
        }
        return new Vorbereitung(dateiService.findePdf(rechnung).orElse(null),
                rechnung.getGeschaeftsdaten().getDokumentNummer(), gesucht);
    }

    /**
     * Zwei gleichzeitig eintreffende Lieferscheine ändern dieselbe Rechnung; wer verliert ({@code @Version}),
     * lädt neu und prüft noch einmal.
     */
    private boolean verknuepfeMitWiederholung(Long rechnungId, String text) {
        for (int versuch = 1;; versuch++) {
            try {
                return Boolean.TRUE.equals(neueTransaktion.execute(status -> verknuepfe(rechnungId, text)));
            } catch (OptimisticLockingFailureException e) {
                if (versuch == VERSUCHE) {
                    throw e;
                }
            }
        }
    }

    /** @return ob mindestens ein Beleg neu verknüpft ist */
    private boolean verknuepfe(Long rechnungId, String text) {
        LieferantDokument rechnung = dokumentRepository.findById(rechnungId).orElse(null);
        if (rechnung == null || !TextbezugAuswahl.istERechnungMitPdf(rechnung)) {
            return false;
        }
        Long lieferantId = rechnung.getLieferant().getId();
        List<LieferantDokument> vorgaenger = auswahl.neueVorgaenger(rechnung, text,
                dokumentRepository.findByLieferantIdOrderByUploadDatumDesc(lieferantId),
                sperreRepository.findByLieferantId(lieferantId));
        if (vorgaenger.isEmpty()) {
            return false;
        }
        rechnung.getVerknuepfteDokumente().addAll(vorgaenger);
        dokumentRepository.save(rechnung);
        log.info("[Textbezug] Rechnung {} -> {} verknüpft", rechnungId,
                vorgaenger.stream().map(LieferantDokument::getId).toList());
        return true;
    }
}
