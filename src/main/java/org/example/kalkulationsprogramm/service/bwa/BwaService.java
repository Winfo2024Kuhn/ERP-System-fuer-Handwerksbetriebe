package org.example.kalkulationsprogramm.service.bwa;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaHerkunft;
import org.example.kalkulationsprogramm.domain.BwaLeseQuelle;
import org.example.kalkulationsprogramm.domain.BwaLeseStatus;
import org.example.kalkulationsprogramm.domain.BwaTyp;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.dto.BwaAendernRequest;
import org.example.kalkulationsprogramm.dto.BwaHandRequest;
import org.example.kalkulationsprogramm.dto.BwaUploadDto;
import org.example.kalkulationsprogramm.repository.BwaPositionRepository;
import org.example.kalkulationsprogramm.repository.BwaUploadRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Lesen, von Hand anlegen, ändern und löschen von BWAs. Das Lesen der Dateien
 * ({@link BwaHochladenService}, {@link BwaLeseService}) und die Zeilen ({@link BwaPositionService})
 * liegen in eigenen Klassen.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BwaService {

    private final BwaUploadRepository uploads;
    private final BwaPositionRepository positionen;
    private final BwaDateiZugriff dateien;

    @Transactional(readOnly = true)
    public List<Integer> jahre() {
        return uploads.findJahre();
    }

    /** Alle BWAs eines Jahres ohne Zeilen; Anzahl und Summe der Zeilen aus einer Sammelabfrage. */
    @Transactional(readOnly = true)
    public List<BwaUploadDto> fuerJahr(int jahr) {
        List<BwaUpload> liste = uploads.findByJahrSortiert(jahr);
        if (liste.isEmpty()) {
            return List.of();
        }
        Map<Long, Object[]> summen = new HashMap<>();
        for (Object[] zeile : positionen.summenJeBwa(liste.stream().map(BwaUpload::getId).toList())) {
            summen.put((Long) zeile[0], zeile);
        }
        return liste.stream().map(b -> {
            Object[] s = summen.get(b.getId());
            return s == null
                    ? BwaMapper.alsDto(b, 0, BigDecimal.ZERO)
                    : BwaMapper.alsDto(b, ((Number) s[1]).longValue(), (BigDecimal) s[2]);
        }).toList();
    }

    @Transactional(readOnly = true)
    public BwaUploadDto mitZeilen(Long id) {
        return BwaMapper.alsDtoMitZeilen(uploads.findMitPositionen(id).orElseThrow(BwaPruefung::bwaFehlt));
    }

    /** Leere, zählende BWA zum Eintippen (ohne Datei). */
    @Transactional
    public BwaUploadDto legeVonHandAn(BwaHandRequest req) {
        int jahr = BwaPruefung.jahr(req == null ? null : req.jahr());
        Integer monat = BwaPruefung.monat(req.monat());
        boolean schonDa = monat == null
                ? uploads.existsByJahrAndMonatIsNullAndDokumentArt(jahr, BwaDokumentArt.SUMMEN_SALDEN)
                : uploads.existsByJahrAndMonatAndDokumentArt(jahr, monat, BwaDokumentArt.SUMMEN_SALDEN);
        pruefeNichtDoppelt(schonDa, jahr, monat);
        BwaUpload bwa = new BwaUpload();
        bwa.setJahr(jahr);
        bwa.setMonat(monat);
        bwa.setTyp(monat == null ? BwaTyp.JAEHRLICH : BwaTyp.MONATLICH);
        bwa.setHerkunft(BwaHerkunft.HAND);
        bwa.setDokumentArt(BwaDokumentArt.SUMMEN_SALDEN);
        bwa.setLeseStatus(BwaLeseStatus.NICHT_GELESEN);
        bwa.setLeseQuelle(BwaLeseQuelle.HAND);
        bwa.setUploadDatum(LocalDateTime.now());
        BwaUpload gespeichert = uploads.save(bwa);
        log.info("[BWA] {} von Hand angelegt", gespeichert.getId());
        return BwaMapper.alsDtoMitZeilen(gespeichert);
    }

    @Transactional
    public BwaUploadDto aendere(Long id, BwaAendernRequest req) {
        BwaUpload bwa = uploads.findMitPositionen(id).orElseThrow(BwaPruefung::bwaFehlt);
        int jahr = BwaPruefung.jahr(req == null ? null : req.jahr());
        Integer monat = BwaPruefung.monat(req.monat());
        BwaDokumentArt art = BwaPruefung.art(req.dokumentArt());
        boolean zeitraumOderArtNeu = !Objects.equals(bwa.getJahr(), jahr) || !Objects.equals(bwa.getMonat(), monat)
                || bwa.getDokumentArt() != art;
        if (art == BwaDokumentArt.SUMMEN_SALDEN && zeitraumOderArtNeu) {
            // Wie beim Anlegen von Hand: je Zeitraum eine zählende Liste. Schon vorhandene Doppel
            // (z. B. eine korrigierte Liste per Mail) blockieren nur, wenn sich hier etwas ändert.
            pruefeNichtDoppelt(monat == null
                    ? uploads.existsByJahrAndMonatIsNullAndDokumentArtAndIdNot(jahr, art, bwa.getId())
                    : uploads.existsByJahrAndMonatAndDokumentArtAndIdNot(jahr, monat, art, bwa.getId()), jahr, monat);
        }
        bwa.setJahr(jahr);
        bwa.setMonat(monat);
        bwa.setTyp(monat == null ? BwaTyp.JAEHRLICH : BwaTyp.MONATLICH);
        bwa.setDokumentArt(art);
        return BwaMapper.alsDtoMitZeilen(uploads.save(bwa));
    }

    private static void pruefeNichtDoppelt(boolean schonDa, int jahr, Integer monat) {
        if (schonDa) {
            String zeitraum = monat == null ? String.valueOf(jahr) : monat + "/" + jahr;
            throw BwaPruefung.ungueltig("Für " + zeitraum + " gibt es schon eine BWA. Bitte die Zeilen dort ergänzen.");
        }
    }

    /** Löscht die BWA samt Zeilen; eine hochgeladene Datei geht mit, ein Mail-Anhang bleibt bei der Mail. */
    @Transactional
    public void loesche(Long id) {
        BwaUpload bwa = uploads.findById(id).orElseThrow(BwaPruefung::bwaFehlt);
        uploads.delete(bwa);
        // Die Datei erst nach dem Commit löschen: Scheitert das Löschen in der Datenbank, bleibt sie da.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dateien.loescheHochgeladene(bwa);
                }
            });
        } else {
            dateien.loescheHochgeladene(bwa);
        }
        log.info("[BWA] {} gelöscht", id);
    }

    /** Datei und Anzeigename für den Download; leer bei Hand-BWA oder fehlender Datei. */
    @Transactional(readOnly = true)
    public Optional<PdfDatei> pdf(Long id) {
        BwaUpload bwa = uploads.findById(id).orElseThrow(BwaPruefung::bwaFehlt);
        return dateien.pfad(bwa).map(pfad -> new PdfDatei(pfad, bwa.getOriginalDateiname()));
    }

    /** Pfad der PDF und der Name, unter dem der Browser sie anbietet. */
    public record PdfDatei(Path pfad, String dateiname) {
    }
}
