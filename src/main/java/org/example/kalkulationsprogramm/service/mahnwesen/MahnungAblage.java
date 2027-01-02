package org.example.kalkulationsprogramm.service.mahnwesen;

import java.nio.file.Path;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/** Legt Mahnungen des Mahnlaufs als Dokument unter der angemahnten Rechnung ab. */
@Component
@RequiredArgsConstructor
public class MahnungAblage
{
    private final DateiSpeicherService dateiSpeicherService;
    private final ProjektDokumentRepository projektDokumentRepository;

    /**
     * Speichert PDF und Eintrag. Eine schon vergebene Mahnnummer wird abgelehnt (keine doppelte Stufe). Ein Brief
     * bekommt noch kein Fälligkeitsdatum: Die Frist läuft erst ab dem Druck ({@link MahnungDruckService}).
     */
    @Transactional
    public ProjektGeschaeftsdokument speichere(MahnungAngaben angaben, Path pdf)
    {
        ProjektGeschaeftsdokument rechnung = angaben.rechnung();
        ZugferdDaten daten = new ZugferdDaten();
        daten.setRechnungsnummer(angaben.nummer());
        daten.setRechnungsdatum(angaben.datum());
        daten.setFaelligkeitsdatum(angaben.faelligAm());
        // Gefordert wird nur, was nach Gutschriften noch offen ist (Issue #223).
        daten.setBetrag(rechnung.getOffenerBetrag());
        daten.setGeschaeftsdokumentart("Mahnung");
        daten.setMahnstufe(angaben.stufe().name());
        daten.setReferenzDokumentId(rechnung.getId());

        ProjektGeschaeftsdokument mahnung = dateiSpeicherService.speichereZugferdDatei(
                pdf, angaben.dateiname(), rechnung.getProjekt().getId(), daten);
        // In derselben Transaktion: ein Brief ist nie ohne die Kennzeichnung sichtbar.
        mahnung.setPerPost(angaben.perPost());
        if (angaben.perPost())
        {
            mahnung.setFristLautBrief(angaben.faelligAm());
            mahnung.setFaelligkeitsdatum(null);
        }
        return mahnung;
    }

    @Transactional
    public void markiereVersendet(Long mahnungId, LocalDate datum)
    {
        var mahnung = projektDokumentRepository.findById(mahnungId)
                .orElseThrow(() -> new IllegalStateException(
                        "Versandtes Mahndokument nicht mehr vorhanden: " + mahnungId));
        mahnung.setEmailVersandDatum(datum);
        projektDokumentRepository.save(mahnung);
    }
}
