package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.DokumentAnalyseService;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionLeser;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionService;
import org.example.kalkulationsprogramm.service.ZugferdExtractorService;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungAbgleich;
import org.example.kalkulationsprogramm.service.preisuebernahme.PreisUebernahmeAnmeldung;
import org.example.kalkulationsprogramm.testsupport.LogMitschnitt;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.ObjectMapper;

/** Alle echten Klassen des Auslesens, für Tests ohne Spring so verdrahtet wie im Betrieb. */
public record AnalyseKette(
        DokumentAnalyseService service,
        DokumentVorschau vorschau,
        PositionenNachlese nachlese,
        BelegVerknuepfung verknuepfung,
        DokumentKiAufruf kiAufruf,
        KiDokumentAnalyse kiAnalyse,
        KiAntwortLeser antwortLeser,
        KiVorschauLeser vorschauLeser,
        ERechnungDatenLeser eRechnung,
        AnalyseDateiZugriff dateiZugriff,
        PreisUebernahmeAnmeldung preisAnmeldung, AngabenSperre sperre) {

    /** Alle Klassen, auf die sich das Auslesen verteilt und die etwas ins Log schreiben. */
    private static final List<Class<?>> SCHREIBEN_INS_LOG = List.of(
            DokumentAnalyseService.class, DokumentVorschau.class, BelegVerknuepfung.class, DokumentKiAufruf.class,
            KiDokumentAnalyse.class, KiAntwortLeser.class, KiVorschauLeser.class, ERechnungDatenLeser.class,
            AnalyseDateiZugriff.class, BelegPartnerAbgleich.class, PflichtfelderPruefung.class,
            PreisUebernahmeAnmeldung.class);

    public static AnalyseKette baue(ObjectMapper mapper, LieferantDokumentRepository dokumente,
            ZugferdExtractorService zugferd, LieferantGeschaeftsdokumentRepository geschaeftsdaten, KiDienst kiDienst,
            ApplicationEventPublisher ereignisse, LieferantDokumentAbgleich abgleich,
            LieferantDokumentVerknuepfungSperreRepository sperren, LieferantDokumentPositionService positionen,
            LieferantDokumentPositionLeser positionLeser, TransactionTemplate transaktion,
            LieferantDokumentDateiService dateien, BankverbindungAbgleich bankverbindungen) {
        AnalyseDateiZugriff dateiZugriff = new AnalyseDateiZugriff(dateien);
        DokumentKiAufruf kiAufruf = new DokumentKiAufruf(kiDienst);
        KiAntwortLeser antwortLeser = new KiAntwortLeser(mapper);
        KiVorschauLeser vorschauLeser = new KiVorschauLeser(mapper);
        KiDokumentAnalyse kiAnalyse = new KiDokumentAnalyse(kiAufruf, antwortLeser, positionLeser, mapper);
        PreisUebernahmeAnmeldung preisAnmeldung = new PreisUebernahmeAnmeldung(mapper, ereignisse);
        ERechnungDatenLeser eRechnung = new ERechnungDatenLeser(zugferd, preisAnmeldung);
        // Ohne Datenbank gibt es nichts zu sperren; echt geprüft in AuslesenGleichzeitigTest.
        AngabenSperre sperre = mock(AngabenSperre.class);
        BelegVerknuepfung verknuepfung = new BelegVerknuepfung(dokumente, abgleich, sperren, ereignisse);
        return new AnalyseKette(
                new DokumentAnalyseService(dokumente, geschaeftsdaten, positionen, bankverbindungen, dateiZugriff,
                        eRechnung, kiAnalyse, preisAnmeldung, new BelegPartnerAbgleich(geschaeftsdaten, positionen),
                        verknuepfung, sperre),
                new DokumentVorschau(dateiZugriff, eRechnung, kiAufruf, vorschauLeser, mapper),
                new PositionenNachlese(dokumente, geschaeftsdaten, positionen, positionLeser, transaktion, dateien,
                        dateiZugriff, kiAufruf, mapper, sperre),
                verknuepfung, kiAufruf, kiAnalyse, antwortLeser, vorschauLeser, eRechnung, dateiZugriff,
                preisAnmeldung, sperre);
    }

    /**
     * Was alle Klassen des Auslesens zusammen ins Log schreiben, während {@code aktion} einmal läuft. Nach Klassen
     * sortiert, nicht nach Zeit. Bewusst immer alle: Sonst prüft ein „steht nicht im Log“ an der Klasse vorbei.
     */
    static List<String> mitLog(Runnable aktion) {
        List<String> log = new ArrayList<>();
        schneideMit(0, log, aktion);
        return log;
    }

    private static void schneideMit(int klasse, List<String> log, Runnable aktion) {
        if (klasse == SCHREIBEN_INS_LOG.size()) {
            aktion.run();
            return;
        }
        log.addAll(LogMitschnitt.von(SCHREIBEN_INS_LOG.get(klasse), () -> schneideMit(klasse + 1, log, aktion)));
    }
}
