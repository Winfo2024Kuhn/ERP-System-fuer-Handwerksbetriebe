package org.example.kalkulationsprogramm.service.dokumentanalyse;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.GelesenesBankkonto;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.UntdidCodeliste;
import org.example.kalkulationsprogramm.dto.BankkontoDto;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.AnalyzeResponse;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionService;
import org.example.kalkulationsprogramm.service.ZugferdExtractorService;
import org.example.kalkulationsprogramm.service.erechnung.AnhangPaarung;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungBankverbindung;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungSkonto;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungZahlungsbedingungen;
import org.example.kalkulationsprogramm.service.preisuebernahme.PreisUebernahmeAnmeldung;
import org.example.kalkulationsprogramm.util.MwstSatz;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Liest die Kopfdaten aus E-Rechnungen (ZUGFeRD-PDF und reine XML), zum Speichern und für die Vorschau.
 * Gibt die Datei keine Rechnungsdaten her, kommt {@code null} – dann liest die KI.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ERechnungDatenLeser {

    private final ZugferdExtractorService zugferdExtractorService;
    private final PreisUebernahmeAnmeldung preisAnmeldung;

    /**
     * Versucht ZUGFeRD-Daten aus PDF zu extrahieren.
     */
    public LieferantGeschaeftsdokument versucheZugferdExtraktion(Path dateiPfad, String dateiname,
            LieferantDokument dokument) {
        try {
            ZugferdDaten zugferd = zugferdExtractorService.extract(dateiPfad.toString(), dateiname);

            // Prüfe ob relevante Daten extrahiert wurden
            if (zugferd.getRechnungsnummer() == null && zugferd.getBetrag() == null) {
                log.debug("Keine ZUGFeRD-Daten in PDF von Dokument {}", dokumentFuerLog(dokument));
                return null;
            }

            log.info("ZUGFeRD-Daten gefunden für Dokument {}: Nr={}, Betrag={}",
                    dokumentFuerLog(dokument), zugferd.getRechnungsnummer(), zugferd.getBetrag());

            // Existierendes Geschaeftsdokument wiederverwenden oder neues erstellen
            LieferantGeschaeftsdokument gd = null;
            if (dokument != null) {
                gd = dokument.getGeschaeftsdaten();
            }

            if (gd == null) {
                gd = new LieferantGeschaeftsdokument();
                if (dokument != null) {
                    gd.setDokument(dokument);
                }
            }
            gd.setDokumentNummer(zugferd.getRechnungsnummer());
            gd.setDokumentDatum(zugferd.getRechnungsdatum());
            gd.setBetragBrutto(zugferd.getBetrag());
            gd.setAiConfidence(1.0); // Strukturierte Daten = 100% Confidence
            gd.setAnalysiertAm(LocalDateTime.now());
            gd.setDatenquelle("ZUGFERD");
            gd.setVerifiziert(true);

            // Erweiterte ZUGFeRD-Felder (Skonto, Netto, Zahlungsziel)
            if (zugferd.getFaelligkeitsdatum() != null) {
                gd.setZahlungsziel(zugferd.getFaelligkeitsdatum());
            }
            if (zugferd.getBetragNetto() != null) {
                gd.setBetragNetto(zugferd.getBetragNetto());
            }
            if (zugferd.getMwstSatz() != null) {
                gd.setMwstSatz(zugferd.getMwstSatz());
            }
            if (zugferd.getSkontoTage() != null) {
                gd.setSkontoTage(zugferd.getSkontoTage());
            }
            if (zugferd.getSkontoProzent() != null) {
                gd.setSkontoProzent(zugferd.getSkontoProzent());
            }
            if (zugferd.getNettoTage() != null) {
                gd.setNettoTage(zugferd.getNettoTage());
            }
            if (zugferd.getBestellnummer() != null) {
                gd.setBestellnummer(zugferd.getBestellnummer());
            }
            if (zugferd.getReferenzNummer() != null) {
                gd.setReferenzNummer(zugferd.getReferenzNummer());
            }

            // Bereits bezahlt (z.B. Amazon, Vorauskasse): nicht mehr in Offene Posten zeigen
            // Das echte Zahldatum liefert die ZUGFeRD-Rechnung nicht; bezahltAm = Rechnungsdatum.
            gd.markiereAutomatischBezahltWenn(zugferd.getBereitsGezahlt(), LocalDate.now());
            gd.setGelesenesBankkonto(bankkonto(zugferd.getBankverbindung(), BankverbindungQuelle.ZUGFERD));

            // Dokumenttyp aus ZUGFeRD-Daten
            if (zugferd.getGeschaeftsdokumentart() != null) {
                LieferantDokumentTyp typ = switch (zugferd.getGeschaeftsdokumentart()) {
                    case "Rechnung" -> LieferantDokumentTyp.RECHNUNG;
                    case "Angebot" -> LieferantDokumentTyp.ANGEBOT;
                    case "Auftragsbestätigung" -> LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG;
                    case "Gutschrift" -> LieferantDokumentTyp.GUTSCHRIFT;
                    case "Lieferschein" -> LieferantDokumentTyp.LIEFERSCHEIN;
                    default -> null;
                };
                if (typ != null) {
                    // Setze detectedTyp auf dem Geschäftsdokument (transient)
                    gd.setDetectedTyp(typ);
                    // Überschreibe auch SONSTIG (Default-Typ) mit erkanntem Typ
                    if (dokument != null && (dokument.getTyp() == null
                            || dokument.getTyp() == LieferantDokumentTyp.SONSTIG)) {
                        dokument.setTyp(typ);
                    }
                }
            }

            // Artikelpositionen verarbeiten und Preise aktualisieren.
            //
            // Bewusst nicht gd.getDetectedTyp(): der stammt aus
            // zugferd.getGeschaeftsdokumentart(), und das faellt auf "Rechnung"
            // zurueck, sobald der Dateiname nichts hergibt. Ein ZUGFeRD-Lieferavis
            // namens "Avis_4711.pdf" wuerde darueber Preise schreiben. Massgeblich
            // ist allein der TypeCode, den die Datei selbst ausweist.
            gd.setPreisTyp(ausgewiesenerTyp(zugferd.getTypeCode())); // Mail-Weg: Preis nach dem Speichern
            if (dokument != null) {
                preisAnmeldung.verarbeiteStrukturiertePositionen(zugferd.getArtikelPositionen(), dokument.getLieferant(),
                        gd.getPreisTyp(), gd.getDokumentDatum(), gd.getDokumentNummer());
            }
            gd.setAusgelesenePositionen(LieferantDokumentPositionService.ausZugferd(zugferd.getArtikelPositionen()));

            return gd;

        } catch (Exception e) {
            log.debug("ZUGFeRD-Extraktion fehlgeschlagen für Dokument {}: {}", dokumentFuerLog(dokument),
                    e.getClass().getSimpleName());
            return null;
        }
    }

    /**
     * Versucht XML-Rechnung zu parsen (z.B. XRechnung, ZUGFeRD-XML).
     */
    public LieferantGeschaeftsdokument versucheXmlExtraktion(String xmlContent, LieferantDokument dokument) {
        try {
            // Einfache Prüfung ob es eine Rechnungs-XML ist
            if (!xmlContent.contains("Invoice") && !xmlContent.contains("CrossIndustryInvoice")) {
                log.debug("XML von Dokument {} ist keine Rechnung", dokumentFuerLog(dokument));
                return null;
            }

            log.info("XML-Rechnung gefunden für Dokument {}", dokumentFuerLog(dokument));

            // Existierendes Geschaeftsdokument wiederverwenden oder neues erstellen
            LieferantGeschaeftsdokument gd = null;
            if (dokument != null) {
                gd = dokument.getGeschaeftsdaten();
            }
            if (gd == null) {
                gd = new LieferantGeschaeftsdokument();
                if (dokument != null) {
                    gd.setDokument(dokument);
                }
            }
            gd.setAiConfidence(1.0); // Strukturierte Daten
            gd.setDatenquelle("XML");
            gd.setVerifiziert(true); // wie beim ZUGFeRD-PDF: strukturiert gelesen, nicht geschätzt
            gd.setAnalysiertAm(LocalDateTime.now());

            // Dokumentnummer extrahieren
            // Die Nummer steht in CII unter ExchangedDocument, in UBL direkt unter der Wurzel. Die
            // erste "ID" der Datei ist in CII die Profil-/Prozesskennung – deshalb gezielt lesen und
            // nur bei nicht sauber lesbarer XML auf die einfache Suche zurückfallen.
            String xmlNummer = AnhangPaarung
                    .rechnungsnummerAusInhalt(xmlContent);
            gd.setDokumentNummer(xmlNummer != null ? xmlNummer
                    : extractXmlValue(xmlContent, "ID", "InvoiceNumber", "ram:ID"));

            // Bruttobetrag (Gesamtsumme inkl. MwSt).
            // UBL: TaxInclusiveAmount/PayableAmount, CII: GrandTotalAmount.
            BigDecimal brutto = parseXmlBetrag(extractXmlValue(xmlContent,
                    "GrandTotalAmount", "PayableAmount", "TaxInclusiveAmount", "ram:GrandTotalAmount"));
            if (brutto != null) {
                gd.setBetragBrutto(brutto);
            }

            // Nettobetrag (Summe ohne MwSt).
            // UBL: TaxExclusiveAmount, CII: TaxBasisTotalAmount.
            BigDecimal netto = parseXmlBetrag(extractXmlValue(xmlContent,
                    "TaxBasisTotalAmount", "TaxExclusiveAmount", "ram:TaxBasisTotalAmount"));

            // MwSt-Satz (z.B. 19.00 -> 0.19, konsistent zur ZUGFeRD-Extraktion).
            BigDecimal mwstSatz = MwstSatz.alsAnteil(parseXmlBetrag(extractXmlValue(xmlContent,
                    "RateApplicablePercent", "ApplicablePercent", "Percent", "ram:RateApplicablePercent")));
            if (mwstSatz != null) {
                gd.setMwstSatz(mwstSatz);
            }

            // Netto notfalls aus Brutto + MwSt-Satz berechnen.
            if (netto == null && brutto != null && mwstSatz != null
                    && mwstSatz.compareTo(BigDecimal.ZERO) > 0) {
                netto = brutto.divide(BigDecimal.ONE.add(mwstSatz), 2, RoundingMode.HALF_UP);
            }
            if (netto != null) {
                gd.setBetragNetto(netto);
            }

            // Rechnungsdatum, Zahlungsziel, Netto-Tage und Skonto: liest nur service/erechnung
            // (CII und UBL, Freitext, Plausibilität der Fälligkeit).
            final LieferantGeschaeftsdokument ziel = gd;
            ERechnungZahlungsbedingungen.ausXml(xmlContent).ifPresent(zahlung -> {
                Feldwerte.uebernimmWennGesetzt(zahlung.rechnungsdatum(), ziel::setDokumentDatum);
                Feldwerte.uebernimmWennGesetzt(zahlung.faellig(), ziel::setZahlungsziel);
                Feldwerte.uebernimmWennGesetzt(zahlung.nettoTage(), ziel::setNettoTage);
                if (zahlung.skonto() != null) {
                    ziel.setSkontoTage(zahlung.skonto().tage());
                    ziel.setSkontoProzent(zahlung.skonto().prozent());
                }
            });

            ziel.setGelesenesBankkonto(bankkonto(ERechnungBankverbindung.ausXml(xmlContent).orElse(null),
                    BankverbindungQuelle.XRECHNUNG));

            // Dokumenttyp aus XML-Inhalt bestimmen (TypeCode per extractXmlValue, unterstützt Namespace-Prefixe)
            LieferantDokumentTyp xmlTyp = LieferantDokumentTyp.RECHNUNG;
            String typeCode = extractXmlValue(xmlContent, "TypeCode", "ram:TypeCode");
            if ("381".equals(typeCode) || xmlContent.contains("CreditNote")) {
                xmlTyp = LieferantDokumentTyp.GUTSCHRIFT;
            }
            gd.setDetectedTyp(xmlTyp);
            if (dokument != null && (dokument.getTyp() == null
                    || dokument.getTyp() == LieferantDokumentTyp.SONSTIG)) {
                dokument.setTyp(xmlTyp);
            }

            // Taugt die XML ueberhaupt? Wenn nicht, faellt die Analyse gleich auf die
            // KI zurueck - dann darf hier auch kein Preis geschrieben werden, sonst
            // laege derselbe Beleg zweimal in der Historie, einmal je Lesart.
            if (gd.getDokumentNummer() == null && gd.getBetragBrutto() == null) {
                return null;
            }

            // Auch die reine XRechnung fuehrt ihre Positionen mit - vorher wurden hier
            // nur die Kopfdaten gelesen und kein Preis aktualisiert.
            //
            // Fuer die Preisuebernahme zaehlt aber nur ein ausdruecklich ausgewiesener
            // Typ, nicht die Annahme "Rechnung" von oben. Sonst laege jede XML ohne
            // TypeCode als Rechnung vor - auch ein Lieferschein (270) oder eine
            // Auftragsbestaetigung (231), also genau das, was die Typpruefung in
            // PreisQuellen aussperren soll.
            var xmlPositionen = zugferdExtractorService.extractLineItems(xmlContent);
            gd.setPreisTyp(ausgewiesenerTyp(typeCode)); // Mail-Weg: Preis nach dem Speichern
            if (dokument != null) {
                preisAnmeldung.verarbeiteStrukturiertePositionen(xmlPositionen, dokument.getLieferant(), gd.getPreisTyp(),
                        gd.getDokumentDatum(), gd.getDokumentNummer());
            }
            gd.setAusgelesenePositionen(LieferantDokumentPositionService.ausZugferd(xmlPositionen));

            return gd;

        } catch (Exception e) {
            log.debug("XML-Extraktion fehlgeschlagen für Dokument {}: {}", dokumentFuerLog(dokument),
                    e.getClass().getSimpleName());
            return null;
        }
    }

    /**
     * ZUGFeRD-Extraktion die ein DTO zurückgibt (für Preview).
     */
    AnalyzeResponse versucheZugferdExtraktionFuerPreview(
            Path dateiPfad, String dateiname) {
        try {
            var zugferd = zugferdExtractorService.extract(dateiPfad.toString(), dateiname);

            if (zugferd.getRechnungsnummer() == null && zugferd.getBetrag() == null) {
                return null;
            }

            log.info("ZUGFeRD-Daten gefunden für Preview: Nr={}, Betrag={}",
                    zugferd.getRechnungsnummer(), zugferd.getBetrag());

            // Dokumenttyp bestimmen
            LieferantDokumentTyp typ = LieferantDokumentTyp.RECHNUNG;
            if (zugferd.getGeschaeftsdokumentart() != null) {
                typ = switch (zugferd.getGeschaeftsdokumentart()) {
                    case "Angebot" -> LieferantDokumentTyp.ANGEBOT;
                    case "Auftragsbestätigung" -> LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG;
                    case "Gutschrift" -> LieferantDokumentTyp.GUTSCHRIFT;
                    default -> LieferantDokumentTyp.RECHNUNG;
                };
            }

            return AnalyzeResponse.builder()
                    .dokumentTyp(typ)
                    .dokumentNummer(zugferd.getRechnungsnummer())
                    .dokumentDatum(zugferd.getRechnungsdatum())
                    .betragNetto(zugferd.getBetragNetto())
                    .betragBrutto(zugferd.getBetrag())
                    .mwstSatz(zugferd.getMwstSatz())
                    .zahlungsziel(zugferd.getFaelligkeitsdatum())
                    .bestellnummer(zugferd.getBestellnummer())
                    .referenzNummer(zugferd.getReferenzNummer())
                    .skontoTage(zugferd.getSkontoTage())
                    .skontoProzent(zugferd.getSkontoProzent())
                    .nettoTage(zugferd.getNettoTage())
                    .bereitsGezahlt(zugferd.getBereitsGezahlt())
                    .aiConfidence(1.0)
                    .analyseQuelle("ZUGFeRD")
                    .bankkonto(BankkontoDto.von(bankkonto(zugferd.getBankverbindung(), BankverbindungQuelle.ZUGFERD)))
                    .build();

        } catch (Exception e) {
            log.debug("ZUGFeRD-Preview fehlgeschlagen: {}", e.getClass().getSimpleName());
            return null;
        }
    }

    /**
     * XML-Extraktion die ein DTO zurückgibt (für Preview).
     */
    AnalyzeResponse versucheXmlExtraktionFuerPreview(
            String xmlContent) {
        try {
            if (!xmlContent.contains("Invoice") && !xmlContent.contains("CrossIndustryInvoice")) {
                return null;
            }

            // Wie beim Speichern: gezielt lesen – in CII ist die erste "ID" die Profilkennung.
            String dokumentNummer = AnhangPaarung
                    .rechnungsnummerAusInhalt(xmlContent);
            if (dokumentNummer == null) {
                dokumentNummer = extractXmlValue(xmlContent, "ID", "InvoiceNumber", "ram:ID");
            }
            BigDecimal betragBrutto = null;
            String betragStr = extractXmlValue(xmlContent, "GrandTotalAmount", "PayableAmount", "ram:GrandTotalAmount");
            if (betragStr != null) {
                try {
                    betragBrutto = new BigDecimal(betragStr.replace(',', '.'));
                } catch (NumberFormatException ignored) {
                }
            }

            if (dokumentNummer == null && betragBrutto == null) {
                return null;
            }

            // Datum, Zahlungsziel, Netto-Tage und Skonto: wie beim Speichern aus service/erechnung.
            var zahlung = ERechnungZahlungsbedingungen.ausXml(xmlContent);
            var skonto = zahlung.map(ERechnungZahlungsbedingungen::skonto);
            return AnalyzeResponse.builder()
                    .dokumentTyp(LieferantDokumentTyp.RECHNUNG)
                    .dokumentNummer(dokumentNummer)
                    .dokumentDatum(zahlung.map(ERechnungZahlungsbedingungen::rechnungsdatum).orElse(null))
                    .zahlungsziel(zahlung.map(ERechnungZahlungsbedingungen::faellig).orElse(null))
                    .nettoTage(zahlung.map(ERechnungZahlungsbedingungen::nettoTage).orElse(null))
                    .betragBrutto(betragBrutto)
                    .skontoTage(skonto.map(ERechnungSkonto::tage).orElse(null))
                    .skontoProzent(skonto.map(ERechnungSkonto::prozent).orElse(null))
                    .aiConfidence(1.0)
                    .analyseQuelle("XML")
                    .bankkonto(BankkontoDto.von(bankkonto(ERechnungBankverbindung.ausXml(xmlContent).orElse(null),
                            BankverbindungQuelle.XRECHNUNG)))
                    .build();

        } catch (Exception e) {
            log.debug("XML-Preview fehlgeschlagen: {}", e.getClass().getSimpleName());
            return null;
        }
    }

    /**
     * Einfache XML-Wert-Extraktion für mehrere mögliche Tag-Namen.
     */
    private String extractXmlValue(String xml, String... tagNames) {
        for (String tag : tagNames) {
            // Versuche verschiedene Formate.
            // (?:\\s[^>]*)? erlaubt Attribute am Tag, z.B. <cbc:PayableAmount currencyID="EUR">.
            // UBL/XRechnung führt Beträge IMMER mit currencyID-Attribut -> ohne diese
            // Toleranz blieben Netto/Brutto leer (Bug: Offene Posten zeigten 0,00 €).
            String[] patterns = {
                    "<" + tag + "(?:\\s[^>]*)?>([^<]+)</" + tag + ">",
                    "<[^:]+:" + tag + "(?:\\s[^>]*)?>([^<]+)</[^:]+:" + tag + ">"
            };
            for (String pattern : patterns) {
                Pattern p = Pattern.compile(pattern);
                Matcher m = p.matcher(xml);
                if (m.find()) {
                    return m.group(1).trim();
                }
            }
        }
        return null;
    }

    /**
     * Parst einen Betrag aus einem XML-Wert (z.B. "867.27" oder "867,27").
     * Gibt {@code null} zurück, wenn der Wert fehlt oder nicht parsbar ist.
     */
    private BigDecimal parseXmlBetrag(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return new BigDecimal(raw.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static GelesenesBankkonto bankkonto(ERechnungBankverbindung konto, BankverbindungQuelle quelle) {
        return konto == null ? null
                : GelesenesBankkonto.vonWennIban(konto.iban(), konto.bic(), konto.kontoinhaber(), quelle);
    }

    /** Kennung eines Dokuments fürs Log, nie der Dateiname: der trägt Namen aus den Rechnungen (DSGVO). */
    private static Object dokumentFuerLog(LieferantDokument dokument) {
        return dokument != null && dokument.getId() != null ? dokument.getId() : "ohne ID";
    }

    /**
     * Dokumenttyp, den die Rechnungsdatei selbst ausweist (UNTDID 1001) - ohne
     * Annahmen.
     *
     * <p>Bewusst getrennt von der Typ-Erkennung fuer die Anzeige: die darf im
     * Zweifel "Rechnung" raten - aus dem Dateinamen oder als Vorgabe -, damit der
     * Beleg in der Dokumentliste einsortiert ist. Fuer die Preisuebernahme waere
     * dasselbe Raten gefaehrlich, weil daraus Kalkulationsdaten werden. Was hier
     * nicht ausdruecklich in der Datei steht, ergibt {@code null} und damit keinen
     * Preis.
     *
     * <p>Deckt alle gebraeuchlichen Rechnungsarten ab, nicht nur 380: Sammel- und
     * Abschlagsrechnungen sind bei Stahlhaendlern und am Bau die Regel.
     *
     * @return der ausgewiesene Typ, oder {@code null} wenn die Datei keinen nennt
     */
    private static LieferantDokumentTyp ausgewiesenerTyp(String typeCode) {
        return UntdidCodeliste.typFuer(typeCode);
    }
}
