package org.example.kalkulationsprogramm.service.beleg;

import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.service.ZahlungsartMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;

/**
 * Holt alte Belege mit Lieferant einmalig in die Bestellkette: geprüfte Rechnungen und Gutschriften, die übrigen
 * Papiere (Lieferschein, Angebot …) auch ungeprüft, Kassenbons nie. Zugeordnete Belege bleiben unberührt.
 *
 * <p>Damit die Offenen Posten nicht mit längst Bezahltem volllaufen, gilt ein Altbeleg als bezahlt; offen ist er nur
 * bei Zahlungsart „Rechnung“. Keine Migration, weil hier dieselben Regeln gelten sollen wie beim Speichern
 * ({@link BelegKette}): Doppel-Prüfung, gespeicherte KI-Auslesung und das Suchen der passenden Bestellung. Je Beleg
 * eine Transaktion; idempotent, weil nur Belege ohne Lieferanten-Dokument gefunden werden. Am Beleg selbst ändert
 * sich nichts, das gilt auch für festgeschriebene.
 */
@Slf4j
@Service
public class BelegKettenNachlauf {

    private static final int BLOCK = 200;

    private enum Ergebnis { UEBERNOMMEN, DOPPEL, NICHTS_ZU_TUN }

    private final BelegRepository belege;
    private final BelegKette kette;
    private final TransactionTemplate transaktion;

    public BelegKettenNachlauf(BelegRepository belege, BelegKette kette,
                               PlatformTransactionManager transactionManager) {
        this.belege = belege;
        this.kette = kette;
        this.transaktion = new TransactionTemplate(transactionManager);
    }

    /** Höchste Beleg-ID; bis hierhin reicht der Altbestand. */
    public long hoechsteBelegId() {
        return belege.findeHoechsteId();
    }

    /**
     * @param bisId nur Belege bis zu dieser ID; neuere laufen über Auslesen und Prüf-Fenster
     * @return {@code true}, wenn kein Beleg gescheitert ist
     */
    public boolean laufe(long bisId) {
        int uebernommen = 0;
        int doppel = 0;
        int gescheitert = 0;
        long nachId = 0;
        List<Long> block;
        do {
            block = belege.findIdsMitLieferantOhneDokument(nachId, bisId, PageRequest.of(0, BLOCK));
            for (Long id : block) {
                nachId = id;
                try {
                    switch (transaktion.execute(status -> uebernehme(id))) {
                        case UEBERNOMMEN -> uebernommen++;
                        case DOPPEL -> doppel++;
                        case NICHTS_ZU_TUN -> { }
                    }
                } catch (RuntimeException e) {
                    // Nur ID und Fehlerart: Ein Beleg hält die anderen nicht auf.
                    gescheitert++;
                    log.warn("[Ketten-Nachlauf] Beleg {} übersprungen: {}", id, e.getClass().getSimpleName());
                }
            }
        } while (block.size() == BLOCK);
        log.info("[Ketten-Nachlauf] {} alte Belege in die Bestellungen übernommen, {} Doppel übersprungen, {} gescheitert",
                uebernommen, doppel, gescheitert);
        return gescheitert == 0;
    }

    private Ergebnis uebernehme(Long id) {
        Beleg beleg = belege.findByIdZumAendern(id).orElse(null);
        if (beleg == null) {
            return Ergebnis.NICHTS_ZU_TUN;
        }
        LieferantDokument dokument = kette.uebernehmeAltbeleg(beleg).orElse(null);
        if (dokument == null) {
            return kette.istDoppel(beleg) ? Ergebnis.DOPPEL : Ergebnis.NICHTS_ZU_TUN;
        }
        // Eingang wie beim Scannen, sonst gälte der ganze Altbestand als heute eingetroffen.
        dokument.setUploadDatum(beleg.getUploadDatum());
        setzeZahlstatus(beleg, dokument);
        return Ergebnis.UEBERNOMMEN;
    }

    private static void setzeZahlstatus(Beleg beleg, LieferantDokument dokument) {
        LieferantGeschaeftsdokument daten = dokument.getGeschaeftsdaten();
        if (!KettenStand.istZahlbar(dokument.getTyp())) {
            return;
        }
        String zahlungsart = beleg.getZahlungsart() != null && !beleg.getZahlungsart().isBlank()
                ? beleg.getZahlungsart().trim() : beleg.getKiZahlungsart();
        if ("Rechnung".equals(ZahlungsartMapper.zuStammdaten(zahlungsart))) {
            daten.nimmBezahltZurueck();
            return;
        }
        LocalDate am = beleg.getBelegDatum() != null ? beleg.getBelegDatum() : beleg.getUploadDatum().toLocalDate();
        // Ohne „Betrag bestätigen“: Sonst stünde der Altbestand in den Offenen Posten wieder zur Prüfung an.
        daten.bezahleVonHand(daten.istGutschrift() ? null : daten.getBetragBrutto(), am);
    }
}
