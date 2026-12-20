package org.example.kalkulationsprogramm.service.preisuebernahme;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.UntdidCodeliste;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.ZugferdExtractorService;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Liest aus der <b>gespeicherten</b> Datei einer E-Rechnung (ZUGFeRD-PDF oder XML, CII oder UBL) den Belegtyp, den sie selbst
 * ausweist (UNTDID-1001-TypeCode, {@link UntdidCodeliste}). Für die Preisübernahme aus gespeicherten Belegen
 * ({@link BelegPreisUebernahme}): Der gespeicherte {@code lieferant_dokument.typ} kann bei ZUGFeRD/XML aus dem
 * Dateinamen geraten sein („Rechnung“ als Vorgabe) – Preise gibt es aber nur bei ausdrücklich ausgewiesenem
 * Typ, genau wie beim ersten Einlesen.
 *
 * <p>Gelesen wird zuerst die Original-XML ({@link LieferantDokumentDateiService#findeOriginalXml}), sonst die
 * Belegdatei; XML direkt, PDF über die eingebettete XML ({@link ZugferdExtractorService}). Jeder Pfad wird vor
 * dem Lesen normalisiert und muss in der Ablage liegen. Fehlt die Datei, liegt sie woanders oder ist sie
 * unlesbar, ist das Ergebnis leer – der Beleg liefert dann keinen Preis. Ins Log kommt nur die Beleg-ID.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AusgewiesenerBelegTyp {

    /**
     * Erstes Typ-Element (mit oder ohne Präfix): {@code TypeCode} im CII-Kopf, {@code InvoiceTypeCode} bzw.
     * {@code CreditNoteTypeCode} in XRechnung-UBL. Andere {@code …TypeCode} (z. B. {@code DocumentTypeCode}
     * einer Anlage) zählen nicht. Possessiv.
     */
    private static final Pattern TYPE_CODE = Pattern.compile(
            "<(?:[A-Za-z0-9_]++:)?(?:Invoice|CreditNote)?+TypeCode(?:\\s[^>]*+)?>([^<]++)</");

    private final LieferantDokumentDateiService dateien;
    private final ZugferdExtractorService zugferd;

    /** @return der in der Datei ausgewiesene Typ; leer, wenn die Datei keinen nennt oder nicht lesbar ist */
    public Optional<LieferantDokumentTyp> lese(LieferantDokument dokument) {
        if (dokument == null) {
            return Optional.empty();
        }
        try {
            Optional<Path> originalXml = dateien.findeOriginalXml(dokument);
            if (originalXml.isPresent()) {
                return sicher(originalXml.get()).flatMap(AusgewiesenerBelegTyp::ausXml);
            }
            Optional<Path> datei = dateien.findeDatei(dokument).flatMap(this::sicher);
            if (datei.isEmpty()) {
                return Optional.empty();
            }
            if (istXml(datei.get(), dokument)) {
                return ausXml(datei.get());
            }
            String name = dokument.getEffektiverDateiname() == null ? "beleg.pdf" : dokument.getEffektiverDateiname();
            ZugferdDaten daten = zugferd.extract(datei.get().toString(), name);
            return Optional.ofNullable(daten).map(ZugferdDaten::getTypeCode).map(UntdidCodeliste::typFuer);
        } catch (RuntimeException e) {
            log.warn("[Preis] Beleg {}: Typ aus der Datei nicht lesbar ({})", dokument.getId(),
                    e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /** Normalisiert und prüft den Pfad: nur reguläre, lesbare Dateien in der Ablage. */
    private Optional<Path> sicher(Path pfad) {
        Path normalisiert = pfad.toAbsolutePath().normalize();
        boolean erlaubt = dateien.liegtInAblage(normalisiert) && Files.isRegularFile(normalisiert)
                && Files.isReadable(normalisiert);
        return erlaubt ? Optional.of(normalisiert) : Optional.empty();
    }

    private static boolean istXml(Path datei, LieferantDokument dokument) {
        String pfadName = datei.getFileName().toString().toLowerCase(Locale.ROOT);
        String anzeigeName = dokument.getEffektiverDateiname() == null ? ""
                : dokument.getEffektiverDateiname().toLowerCase(Locale.ROOT);
        return pfadName.endsWith(".xml") || anzeigeName.endsWith(".xml");
    }

    private static Optional<LieferantDokumentTyp> ausXml(Path datei) {
        try {
            String xml = ZugferdExtractorService.dekodiereXml(Files.readAllBytes(datei));
            Matcher treffer = TYPE_CODE.matcher(xml == null ? "" : xml);
            return treffer.find() ? Optional.ofNullable(UntdidCodeliste.typFuer(treffer.group(1).trim()))
                    : Optional.empty();
        } catch (IOException e) {
            return Optional.empty();
        }
    }
}
