package org.example.kalkulationsprogramm.dto.Anfrage;

import org.example.kalkulationsprogramm.dto.dateistaende.DokumentMitStaenden;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AnfrageDokumentResponseDto implements DokumentMitStaenden {
    private Long id;
    private String originalDateiname;
    private String gespeicherterDateiname;
    private String dateityp;
    private String url;
    private String thumbnailUrl;
    private String dokumentGruppe;
    private LocalDate uploadDatum;
    private LocalDate emailVersandDatum;

    private String anrede;
    private String rechnungsnummer;
    private LocalDate rechnungsdatum;
    private LocalDate faelligkeitsdatum;
    private String geschaeftsdokumentart;
    private BigDecimal rechnungsbetrag;
    private boolean bezahlt;
    private String netzwerkPfad;
    /** Frühere Stände: passende Dateiart bzw. eingeschaltet. Nur in Dokumentliste und Antwort beim Hochladen. */
    private boolean staendeMoeglich;
    private boolean staendeAktiv;
}
