package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.pdf.PdfBerichtBausteine;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.service.pdf.PdfFirmenDesign;
import org.example.kalkulationsprogramm.service.regieberichtpdf.RegieberichtGruppierung;
import org.example.kalkulationsprogramm.service.regieberichtpdf.RegieberichtHinweise;
import org.example.kalkulationsprogramm.util.PdfWriterFabrik;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Regiebericht / Zeitnachweis eines Projekts als PDF. Logo und Firmenfarbe (Titel,
 * Tabellenkopf, Gesamtstunden, Kurzhinweis) kommen aus {@link PdfFirmenDesign}.
 *
 * <p>Diese Klasse lädt die Buchungen und setzt das PDF zusammen. Gruppieren und Sortieren
 * erledigt {@link RegieberichtGruppierung}, die Hinweise zur Lohnabrechnung baut
 * {@link RegieberichtHinweise}.</p>
 */
@Service
@RequiredArgsConstructor
public class ProjektAuswertungPdfService {

    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter DATUM_KURZ = DateTimeFormatter.ofPattern("dd.MM.yy");
    private static final DateTimeFormatter UHRZEIT = DateTimeFormatter.ofPattern("HH:mm");

    private static final String[] SPALTEN = { "Mitarbeiter", "Qualifikation", "Arbeitsgang", "Produktkategorie",
            "Datum", "Start", "Ende", "Std." };
    private static final float[] SPALTENBREITEN = { 2.2f, 1.8f, 2f, 3f, 1.6f, 1.2f, 1.2f, 1.1f };

    private final ZeitbuchungRepository zeitbuchungRepository;
    private final PdfFirmenDesign pdfFirmenDesign;

    /**
     * Erzeugt den Regiebericht-PDF.
     *
     * @param sortField Spalte: "mitarbeiter" | "datum" | "dauer" | "produktkategorie" | "arbeitsgang"
     * @param sortDir   "asc" | "desc"
     * @param groupBy   Gruppierung: "arbeitsgang" | "qualifikation" | "mitarbeiter" | "datum" | "produktkategorie"
     */
    public Path generatePdf(Long projektId, LocalDate von, LocalDate bis,
                            String sortField, String sortDir, String groupBy) {
        return generatePdf(projektId, von, bis, null, sortField, sortDir, groupBy);
    }

    /**
     * Wie {@link #generatePdf(Long, LocalDate, LocalDate, String, String, String)}, auf Wunsch nur
     * mit den Buchungen eines Mitarbeiters.
     *
     * @param mitarbeiterId nur Buchungen dieses Mitarbeiters; {@code null} = alle
     */
    public Path generatePdf(Long projektId, LocalDate von, LocalDate bis, Long mitarbeiterId,
                            String sortField, String sortDir, String groupBy) {

        List<Zeitbuchung> alleBuchungen = ladeBuchungen(projektId, von, bis, mitarbeiterId);
        if (alleBuchungen.isEmpty()) {
            throw new RuntimeException("Keine Buchungen für diesen Zeitraum gefunden.");
        }

        Zeitbuchung reference = alleBuchungen.getFirst();
        String bauvorhaben = reference.getProjekt().getBauvorhaben();
        String kunde = reference.getProjekt().getKunde();
        String auftrag = reference.getProjekt().getAuftragsnummer();

        String effectiveGroupBy = groupBy == null ? "arbeitsgang" : groupBy;
        Map<String, List<Zeitbuchung>> gruppen = RegieberichtGruppierung.gruppiere(alleBuchungen, effectiveGroupBy);

        try {
            Path dir = Path.of("uploads");
            Files.createDirectories(dir);
            Path temp = Files.createTempFile(dir, "regiebericht-", ".pdf");
            Document doc = new Document(PageSize.A4.rotate());
            PdfWriterFabrik.writer(doc, Files.newOutputStream(temp));
            doc.open();

            // Titelzeile in Firmenfarbe links, Firmenlogo rechts oben
            PdfDesign design = pdfFirmenDesign.laden();
            PdfBerichtBausteine.kopf(doc, design, "REGIEBERICHT / ZEITNACHWEIS",
                    "Gruppiert nach: " + RegieberichtGruppierung.groupByLabel(effectiveGroupBy));
            addProjektdaten(doc, bauvorhaben, kunde, auftrag);
            addZeitraum(doc, von, bis);
            if (mitarbeiterId != null) {
                addMitarbeiter(doc, alleBuchungen);
            }
            doc.add(RegieberichtHinweise.buildKurzHinweis(design));
            doc.add(new Paragraph(" "));

            BigDecimal gesamtStunden = BigDecimal.ZERO;
            Map<String, Long> gesamtMinutenJeQualifikation = new HashMap<>();
            for (Map.Entry<String, List<Zeitbuchung>> gruppe : gruppen.entrySet()) {
                List<Zeitbuchung> sortiert = sortiere(gruppe.getValue(), sortField, sortDir);
                gesamtStunden = gesamtStunden.add(
                        addGruppe(doc, design, gruppe.getKey(), sortiert, gesamtMinutenJeQualifikation));
            }
            addGesamtsummen(doc, design, gesamtMinutenJeQualifikation, gesamtStunden);

            doc.add(RegieberichtHinweise.buildVerbindlichkeitsHinweis());
            addFusszeile(doc);

            doc.close();
            return temp;

        } catch (Exception e) {
            throw new RuntimeException("Fehler beim Generieren des Regieberichts", e);
        }
    }

    // ===================== Buchungen =====================

    private List<Zeitbuchung> ladeBuchungen(Long projektId, LocalDate von, LocalDate bis, Long mitarbeiterId) {
        return zeitbuchungRepository.findByProjektId(projektId).stream()
                .filter(b -> mitarbeiterId == null
                        || (b.getMitarbeiter() != null && mitarbeiterId.equals(b.getMitarbeiter().getId())))
                .filter(b -> imZeitraum(b, von, bis))
                .sorted(Comparator.comparing(Zeitbuchung::getStartZeit,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private static boolean imZeitraum(Zeitbuchung b, LocalDate von, LocalDate bis) {
        if (von == null && bis == null) return true;
        if (b.getStartZeit() == null) return false;
        LocalDate tag = b.getStartZeit().toLocalDate();
        return (von == null || !tag.isBefore(von)) && (bis == null || !tag.isAfter(bis));
    }

    private static List<Zeitbuchung> sortiere(List<Zeitbuchung> buchungen, String sortField, String sortDir) {
        Comparator<Zeitbuchung> comparator = RegieberichtGruppierung.buildComparator(sortField);
        if ("desc".equalsIgnoreCase(sortDir)) comparator = comparator.reversed();
        List<Zeitbuchung> sortiert = new ArrayList<>(buchungen);
        sortiert.sort(comparator);
        return sortiert;
    }

    private static long minuten(Zeitbuchung b) {
        if (b.getStartZeit() == null || b.getEndeZeit() == null) return 0;
        return Duration.between(b.getStartZeit(), b.getEndeZeit()).toMinutes();
    }

    private static BigDecimal stunden(long minuten) {
        return new BigDecimal(minuten).divide(new BigDecimal(60), 2, RoundingMode.HALF_UP);
    }

    // ===================== Kopf und Fuß =====================

    private static Font kopfSchrift() {
        return FontFactory.getFont(FontFactory.HELVETICA, 12, new Color(100, 100, 100));
    }

    private static void addProjektdaten(Document doc, String bauvorhaben, String kunde, String auftrag) {
        Font schrift = kopfSchrift();
        PdfPTable table = new PdfPTable(2);
        table.setWidthPercentage(100);
        table.addCell(noBorderCell("Bauvorhaben: " + bauvorhaben, schrift));
        table.addCell(noBorderCell("Kunde: " + kunde, schrift));
        table.addCell(noBorderCell("Auftrag: " + (auftrag != null ? auftrag : "-"), schrift));
        table.addCell(noBorderCell("Datum: " + LocalDate.now().format(DATUM), schrift));
        doc.add(table);
        doc.add(new Paragraph(" "));
    }

    private static void addZeitraum(Document doc, LocalDate von, LocalDate bis) {
        if (von == null && bis == null) return;
        String zeitraum = "Zeitraum: " + (von != null ? von.format(DATUM) : "Anfang")
                + " – " + (bis != null ? bis.format(DATUM) : "Ende");
        doc.add(new Paragraph(zeitraum, kopfSchrift()));
        doc.add(new Paragraph(" "));
    }

    private static void addMitarbeiter(Document doc, List<Zeitbuchung> buchungen) {
        Mitarbeiter m = buchungen.stream().map(Zeitbuchung::getMitarbeiter).filter(Objects::nonNull)
                .findFirst().orElse(null);
        if (m == null) return;
        doc.add(new Paragraph("Mitarbeiter: " + m.getVorname() + " " + m.getNachname(), kopfSchrift()));
        doc.add(new Paragraph(" "));
    }

    private static void addFusszeile(Document doc) {
        doc.add(new Paragraph(" "));
        Font footerFont = FontFactory.getFont(FontFactory.HELVETICA, 9, new Color(148, 163, 184));
        Paragraph footer = new Paragraph(
                "Dieses Dokument wurde maschinell erstellt und ist ohne Unterschrift gültig.", footerFont);
        footer.setAlignment(Element.ALIGN_CENTER);
        doc.add(footer);
    }

    // ===================== Gruppen =====================

    /**
     * Überschrift, Tabelle und Summen einer Gruppe; zählt die Minuten je Qualifikation in
     * {@code gesamtMinuten} mit.
     *
     * @return Stunden der Gruppe, auf zwei Stellen gerundet
     */
    private static BigDecimal addGruppe(Document doc, PdfDesign design, String titel, List<Zeitbuchung> buchungen,
                                        Map<String, Long> gesamtMinuten) {
        Paragraph ueberschrift = new Paragraph(titel,
                FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, new Color(30, 41, 59)));
        ueberschrift.setSpacingBefore(8f);
        doc.add(ueberschrift);
        doc.add(new Paragraph(" ", FontFactory.getFont(FontFactory.HELVETICA, 6)));

        PdfPTable table = new PdfPTable(SPALTENBREITEN);
        table.setWidthPercentage(100);
        table.setSpacingBefore(4f);
        for (String spalte : SPALTEN) {
            table.addCell(PdfBerichtBausteine.kopfZelle(spalte, design, Element.ALIGN_LEFT));
        }

        long gruppenMinuten = 0;
        boolean alt = false;
        Map<String, Long> minutenJeQualifikation = new HashMap<>();
        for (Zeitbuchung b : buchungen) {
            String qualifikation = qualifikation(b);
            long minuten = minuten(b);
            gruppenMinuten += minuten;
            minutenJeQualifikation.merge(qualifikation, minuten, Long::sum);
            gesamtMinuten.merge(qualifikation, minuten, Long::sum);
            addBuchung(table, b, alt ? design.akzentHell() : Color.WHITE);
            alt = !alt;
        }

        BigDecimal gruppenStunden = stunden(gruppenMinuten);
        addGruppenSummen(table, titel, minutenJeQualifikation, gruppenStunden);
        doc.add(table);
        doc.add(new Paragraph(" "));
        return gruppenStunden;
    }

    private static void addBuchung(PdfPTable table, Zeitbuchung b, Color bg) {
        String[] werte = {
                b.getMitarbeiter() != null
                        ? b.getMitarbeiter().getVorname() + " " + b.getMitarbeiter().getNachname() : "Unbekannt",
                qualifikation(b),
                arbeitsgang(b),
                kategoriePfad(b),
                b.getStartZeit() != null ? b.getStartZeit().format(DATUM_KURZ) : "",
                b.getStartZeit() != null ? b.getStartZeit().format(UHRZEIT) : "",
                b.getEndeZeit() != null ? b.getEndeZeit().format(UHRZEIT) : "",
                "%.2f".formatted(minuten(b) / 60.0)
        };
        Font schrift = PdfBerichtBausteine.schrift(9, Font.NORMAL, PdfDesign.TEXT_ZELLE);
        for (String wert : werte) {
            PdfPCell cell = new PdfPCell(new Phrase(wert, schrift));
            cell.setBackgroundColor(bg);
            cell.setPaddingTop(7f);
            cell.setPaddingBottom(7f);
            cell.setPaddingLeft(6f);
            cell.setPaddingRight(6f);
            table.addCell(mitUnterlinie(cell));
        }
    }

    private static String qualifikation(Zeitbuchung b) {
        return b.getMitarbeiter() != null && b.getMitarbeiter().getQualifikation() != null
                ? b.getMitarbeiter().getQualifikation().getBezeichnung() : "–";
    }

    private static String arbeitsgang(Zeitbuchung b) {
        if (b.getArbeitsgangStundensatz() != null && b.getArbeitsgangStundensatz().getArbeitsgang() != null) {
            return b.getArbeitsgangStundensatz().getArbeitsgang().getBeschreibung();
        }
        return b.getArbeitsgang() != null ? b.getArbeitsgang().getBeschreibung() : "–";
    }

    private static String kategoriePfad(Zeitbuchung b) {
        return b.getProjektProduktkategorie() == null ? "–"
                : RegieberichtGruppierung.buildKategoriePfad(b.getProjektProduktkategorie().getProduktkategorie());
    }

    // ===================== Summen =====================

    private static void addGruppenSummen(PdfPTable table, String titel, Map<String, Long> minutenJeQualifikation,
                                         BigDecimal gruppenStunden) {
        Font cellFont = PdfBerichtBausteine.schrift(9, Font.NORMAL, PdfDesign.TEXT_ZELLE);
        for (Map.Entry<String, Long> q : minutenJeQualifikation.entrySet()) {
            table.addCell(mitUnterlinie(
                    gruppenLabel("Summe " + q.getKey() + "stunden", cellFont, Color.WHITE, 6f)));
            table.addCell(mitUnterlinie(gruppenWert(stunden(q.getValue()) + " h", cellFont, Color.WHITE, 6f)));
        }
        Font sumFont = PdfBerichtBausteine.schrift(9, Font.BOLD, PdfDesign.TEXT_ZELLE);
        table.addCell(gruppenLabel("Summe " + titel, sumFont, PdfDesign.SUMME_HINTERGRUND, 10f));
        table.addCell(gruppenWert(gruppenStunden + " h", sumFont, PdfDesign.SUMME_HINTERGRUND, 10f));
    }

    private static PdfPCell gruppenLabel(String text, Font font, Color bg, float abstand) {
        PdfPCell cell = summenZelle(text, font, bg, abstand);
        cell.setColspan(SPALTEN.length - 1);
        cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        cell.setPaddingRight(12f);
        return cell;
    }

    private static PdfPCell gruppenWert(String text, Font font, Color bg, float abstand) {
        PdfPCell cell = summenZelle(text, font, bg, abstand);
        cell.setPaddingLeft(8f);
        return cell;
    }

    private static void addGesamtsummen(Document doc, PdfDesign design, Map<String, Long> minutenJeQualifikation,
                                        BigDecimal gesamtStunden) {
        PdfPTable table = new PdfPTable(2);
        table.setWidths(new float[]{ 3f, 1f });
        table.setWidthPercentage(50);
        table.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.setSpacingBefore(16f);

        Font labelFont = PdfBerichtBausteine.schrift(11, Font.NORMAL, PdfDesign.TEXT_ZELLE);
        for (Map.Entry<String, Long> q : minutenJeQualifikation.entrySet()) {
            addGesamtzeile(table, "Summe " + q.getKey() + "stunden:", stunden(q.getValue()), labelFont, design, 8f);
        }
        Font totalFont = PdfBerichtBausteine.schrift(14, Font.BOLD, design.akzent());
        addGesamtzeile(table, "Gesamtstunden:", gesamtStunden, totalFont, design, 12f);
        doc.add(table);
    }

    private static void addGesamtzeile(PdfPTable table, String text, BigDecimal stunden, Font font,
                                       PdfDesign design, float abstand) {
        PdfPCell label = summenZelle(text, font, design.akzentHell(), abstand);
        label.setHorizontalAlignment(Element.ALIGN_RIGHT);
        label.setPaddingRight(12f);
        label.setPaddingLeft(16f);
        table.addCell(label);

        PdfPCell wert = summenZelle(stunden + " h", font, design.akzentHell(), abstand);
        wert.setHorizontalAlignment(Element.ALIGN_RIGHT);
        wert.setPaddingRight(16f);
        table.addCell(wert);
    }

    // ===================== Zellen =====================

    private static PdfPCell summenZelle(String text, Font font, Color bg, float abstandObenUnten) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(bg);
        cell.setPaddingTop(abstandObenUnten);
        cell.setPaddingBottom(abstandObenUnten);
        cell.setBorder(Rectangle.NO_BORDER);
        return cell;
    }

    private static PdfPCell mitUnterlinie(PdfPCell cell) {
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(PdfDesign.RAHMEN);
        cell.setBorderWidth(0.5f);
        return cell;
    }

    private static PdfPCell noBorderCell(String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPadding(4f);
        return cell;
    }
}
