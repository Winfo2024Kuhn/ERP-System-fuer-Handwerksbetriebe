package org.example.kalkulationsprogramm.service.mahnwesen;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.mahnwesen.MahnungDruckDto;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.pdf.PdfOrdnerAblage;
import org.example.kalkulationsprogramm.util.NachCommit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Mahnung eines Kunden ohne E-Mail-Adresse drucken. Der Mahnlauf legt sie nur ab; bis jemand druckt,
 * vergehen oft Tage. „Druck vorbereiten“ bringt den Brief deshalb auf den heutigen Tag, „gedruckt“ merkt sich
 * den Tag. Erst damit läuft die Zahlungsfrist, und erst nach ihrem Ablauf folgt die nächste Mahnstufe
 * ({@link Mahnfolge}). Solange der Brief weder gedruckt noch gemailt ist, ist das Fälligkeitsdatum leer.
 */
@Service
public class MahnungDruckService
{
    private final ProjektDokumentRepository dokumente;
    private final FirmeninformationRepository firmen;
    private final MahnungPdfBau pdfBau;
    private final Clock clock;
    private final PdfOrdnerAblage ablage;

    public MahnungDruckService(ProjektDokumentRepository dokumente, FirmeninformationRepository firmen,
            MahnungPdfBau pdfBau, Clock clock, @Value("${file.upload-dir}") String uploadDir)
    {
        this.dokumente = dokumente;
        this.firmen = firmen;
        this.pdfBau = pdfBau;
        this.clock = clock;
        this.ablage = new PdfOrdnerAblage(Path.of(uploadDir));
    }

    /**
     * Liefert die druckfertige Mahnung. Solange sie nicht gedruckt ist, wird der Brief jedes Mal neu gebaut:
     * heutiges Datum, neue Zahlungsfrist, aktuelle Anschrift und aktuell offener Betrag; die Nummer bleibt. Auch am
     * selben Tag, denn Anschrift oder Betrag können sich gerade geändert haben. Das Druckdatum setzt erst
     * {@link #alsGedrucktMerken}. Das Fälligkeitsdatum bleibt leer, solange der Brief weder gedruckt noch gemailt ist.
     *
     * @throws ResponseStatusException 404 unbekannt, 400 per E-Mail verschickt, Rechnung bezahlt oder nichts mehr offen
     */
    @Transactional
    public MahnungDruckDto druckVorbereiten(Long mahnungId)
    {
        ProjektGeschaeftsdokument mahnung = ladeBrief(mahnungId);
        if (mahnung.getReferenzDokument().isBezahlt())
        {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Die Rechnung ist schon bezahlt. Die Mahnung wird nicht mehr gebraucht.");
        }
        BigDecimal offen = mahnung.getReferenzDokument().getOffenerBetrag();
        if (offen != null && offen.signum() <= 0)
        {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Bei dieser Rechnung ist nichts mehr offen. Die Mahnung wird nicht mehr gebraucht.");
        }
        if (mahnung.getGedrucktAm() == null)
        {
            erneuere(mahnung, LocalDate.now(clock));
        }
        return MahnungDruckDto.von(mahnung);
    }

    /**
     * Merkt sich den heutigen Tag als Druckdatum und setzt als Fälligkeit die Frist, die auf dem Brief steht, auch
     * wenn die Einstellung inzwischen anders ist. Ist der Brief schon gedruckt, ändert sich nichts.
     */
    @Transactional
    public MahnungDruckDto alsGedrucktMerken(Long mahnungId)
    {
        ProjektGeschaeftsdokument mahnung = ladeBrief(mahnungId);
        if (mahnung.getGedrucktAm() == null)
        {
            LocalDate heute = LocalDate.now(clock);
            mahnung.setFaelligkeitsdatum(fristende(mahnung, heute));
            mahnung.setGedrucktAm(heute);
        }
        return MahnungDruckDto.von(mahnung);
    }

    /** Was auf dem Papier steht, gilt. Gerechnet wird nur, wenn das nicht gespeichert ist. */
    private LocalDate fristende(ProjektGeschaeftsdokument mahnung, LocalDate heute)
    {
        if (mahnung.getFristLautBrief() != null)
        {
            return mahnung.getFristLautBrief();
        }
        LocalDate briefdatum = mahnung.getRechnungsdatum() != null ? mahnung.getRechnungsdatum() : heute;
        return briefdatum.plusDays(firma().mahnfristTage(mahnung.getMahnstufe()));
    }

    /** Gesperrt bis zum Commit: Gleichzeitige Aufrufe laufen nacheinander, jeder baut auf dem Stand des vorigen auf. */
    private ProjektGeschaeftsdokument ladeBrief(Long mahnungId)
    {
        ProjektGeschaeftsdokument mahnung = dokumente.findGeschaeftsdokumentByIdForUpdate(mahnungId)
                .filter(d -> d.getMahnstufe() != null && d.getReferenzDokument() != null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Mahnung nicht gefunden."));
        if (!mahnung.isPerPost())
        {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Diese Mahnung wurde per E-Mail verschickt und muss nicht gedruckt werden.");
        }
        return mahnung;
    }

    /**
     * Die neue PDF liegt unter einem neuen Namen daneben, die alte fällt erst nach dem Commit weg: Ein Fehler
     * lässt immer den alten Brief vollständig stehen. Hat der Kunde schon eine Fassung per E-Mail, bleibt deren
     * Fälligkeit bis zum Druck.
     */
    private void erneuere(ProjektGeschaeftsdokument mahnung, LocalDate heute)
    {
        ProjektGeschaeftsdokument rechnung = mahnung.getReferenzDokument();
        MahnungAngaben angaben = MahnungAngaben.fuer(rechnung, mahnung.getMahnstufe(), firma(), heute)
                .alsBrief(mahnung.getDokumentid());
        byte[] pdf = pdfBau.pdf(pdfBau.entwurf(angaben));

        String alterName = mahnung.getGespeicherterDateiname();
        mahnung.setGespeicherterDateiname(ablage.speichereBisZumRollback(pdf));
        mahnung.setDateigroesse((long) pdf.length);
        mahnung.setRechnungsdatum(angaben.datum());
        mahnung.setFristLautBrief(angaben.faelligAm());
        if (mahnung.getEmailVersandDatum() == null)
        {
            mahnung.setFaelligkeitsdatum(null);
        }
        mahnung.setBruttoBetrag(rechnung.getOffenerBetrag());
        NachCommit.ausfuehren(() -> ablage.loesche(alterName));
    }

    private Firmeninformation firma()
    {
        return firmen.findById(1L).orElseGet(Firmeninformation::new);
    }
}
