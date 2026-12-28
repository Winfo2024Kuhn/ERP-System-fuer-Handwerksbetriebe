package org.example.kalkulationsprogramm.service.mahnwesen;

import static org.example.kalkulationsprogramm.service.mahnwesen.MahnPlatzhalter.DATUM_FORMAT;

import java.time.LocalDate;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.util.Briefanrede;
import org.springframework.web.util.HtmlUtils;

/**
 * Feste Texte des Mahn-PDFs: die Forderungs-Box (immer dabei) und die Rückfall-Texte, wenn im
 * Formularwesen keine Textbausteine für die Mahnstufe zugewiesen sind. Rein, ohne Spring.
 */
final class MahnTexte
{
    private MahnTexte() {}

    static String anrede(Map<String, String> ctx)
    {
        // Der Name ist Klartext: maskieren, bevor er ins PDF-HTML geht.
        String briefanrede = Briefanrede.ausKontext(ctx);
        return "<p>" + HtmlUtils.htmlEscape(briefanrede, "UTF-8") + ",</p>";
    }

    static String einleitung(String typLabel,
            ProjektGeschaeftsdokument rechnung,
            long tageUeberfaellig)
    {
        String rechnungsNr = MahnPlatzhalter.nullSafe(rechnung.getDokumentid());
        String bv = MahnPlatzhalter.nullSafe(rechnung.getProjekt() != null ? rechnung.getProjekt().getBauvorhaben() : "");
        return switch (typLabel)
        {
            case "Zahlungserinnerung" -> "<p>vermutlich ist es Ihrer Aufmerksamkeit entgangen, "
                    + "dass die Rechnung mit der Nummer <strong>" + rechnungsNr + "</strong>"
                    + (bv.isBlank() ? "" : " für das Bauvorhaben <strong>" + bv + "</strong>")
                    + " seit <strong>" + tageUeberfaellig + " Tagen</strong> "
                    + "überfällig ist und noch nicht beglichen wurde.</p>";
            case "1. Mahnung" -> "<p>trotz unserer Zahlungserinnerung haben wir bisher keinen "
                    + "Zahlungseingang für die Rechnung <strong>" + rechnungsNr + "</strong>"
                    + (bv.isBlank() ? "" : " (Bauvorhaben <strong>" + bv + "</strong>)")
                    + " feststellen können. Die Rechnung ist seit <strong>"
                    + tageUeberfaellig + " Tagen</strong> überfällig.</p>";
            case "2. Mahnung" -> "<p>leider mussten wir feststellen, dass die Rechnung "
                    + "<strong>" + rechnungsNr + "</strong>"
                    + (bv.isBlank() ? "" : " für das Bauvorhaben <strong>" + bv + "</strong>")
                    + " auch nach unserer 1. Mahnung noch immer nicht beglichen wurde "
                    + "(<strong>" + tageUeberfaellig + " Tage</strong> überfällig).</p>";
            default -> "<p>Die Rechnung " + rechnungsNr + " ist seit " + tageUeberfaellig
                    + " Tagen überfällig.</p>";
        };
    }

    static String forderung(ProjektGeschaeftsdokument rechnung,
            long tageUeberfaellig,
            LocalDate neuesFaelligkeitsdatum)
    {
        String betrag = MahnPlatzhalter.formatBetrag(rechnung.getOffenerBetrag());
        String rdat = rechnung.getRechnungsdatum() != null
                ? rechnung.getRechnungsdatum().format(DATUM_FORMAT) : "—";
        String fdat = rechnung.getFaelligkeitsdatum() != null
                ? rechnung.getFaelligkeitsdatum().format(DATUM_FORMAT) : "—";
        return "<p><strong>Offene Forderung:</strong><br>"
                + "Rechnungsnummer: <strong>" + MahnPlatzhalter.nullSafe(rechnung.getDokumentid()) + "</strong><br>"
                + "Rechnungsdatum: " + rdat + "<br>"
                + "Ursprüngliches Fälligkeitsdatum: " + fdat + "<br>"
                + "Tage überfällig: <strong>" + tageUeberfaellig + "</strong><br>"
                + "Offener Betrag: <strong>" + betrag + "</strong><br>"
                + "Neues Zahlungsziel: <strong>" + neuesFaelligkeitsdatum.format(DATUM_FORMAT)
                + "</strong></p>";
    }

    static String schluss(String typLabel, LocalDate neuesFaelligkeitsdatum, boolean perPost)
    {
        String datum = neuesFaelligkeitsdatum.format(DATUM_FORMAT);
        return switch (typLabel)
        {
            case "Zahlungserinnerung" -> "<p>Bitte überweisen Sie den ausstehenden Betrag bis zum "
                    + "<strong>" + datum + "</strong>. Sollte sich Ihre Zahlung mit dieser Erinnerung "
                    + "überschnitten haben, betrachten Sie "
                    + (perPost ? "dieses Schreiben" : "diese E-Mail") + " bitte als gegenstandslos.</p>";
            case "1. Mahnung" -> "<p>Wir bitten Sie, den ausstehenden Betrag umgehend, spätestens bis zum "
                    + "<strong>" + datum + "</strong> zu überweisen, um zusätzliche Mahngebühren "
                    + "zu vermeiden.</p>";
            case "2. Mahnung" -> "<p>Wir fordern Sie hiermit letztmalig auf, den ausstehenden Betrag "
                    + "bis zum <strong>" + datum + "</strong> zu überweisen. Andernfalls sehen wir uns "
                    + "gezwungen, die Forderung an ein Inkassobüro zu übergeben oder gerichtliche "
                    + "Schritte einzuleiten. Die dadurch entstehenden Kosten gehen zu Ihren Lasten.</p>";
            default -> "<p>Bitte überweisen Sie bis zum <strong>" + datum + "</strong>.</p>";
        };
    }
}
