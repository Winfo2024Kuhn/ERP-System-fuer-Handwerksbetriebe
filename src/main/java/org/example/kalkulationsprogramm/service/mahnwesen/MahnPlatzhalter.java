package org.example.kalkulationsprogramm.service.mahnwesen;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.service.skonto.SkontoTexte;
import org.example.kalkulationsprogramm.util.Briefanrede;

/** Werte für die {@code {{PLATZHALTER}}} in Mahn-Mail und Textbausteinen des Mahn-PDFs. Rein, ohne Spring. */
final class MahnPlatzhalter
{
    static final DateTimeFormatter DATUM_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private MahnPlatzhalter() {}

    static Map<String, String> kontext(MahnungAngaben angaben, AusgangsGeschaeftsDokument angemahnt)
    {
        ProjektGeschaeftsdokument rechnung = angaben.rechnung();
        String typLabel = angaben.label();
        LocalDate heute = angaben.datum();
        LocalDate neuesFaelligkeitsdatum = angaben.faelligAm();
        Map<String, String> ctx = new HashMap<>();
        Projekt projekt = rechnung.getProjekt();
        Kunde kunde = projekt != null ? projekt.getKundenId() : null;

        // Mahn-spezifische Tokens
        ctx.put("MAHNNUMMER", angaben.nummer());
        ctx.put("MAHNSTUFE", typLabel);
        ctx.put("NEUES_FAELLIGKEITSDATUM", neuesFaelligkeitsdatum.format(DATUM_FORMAT));
        ctx.put("TAGE_UEBERFAELLIG", String.valueOf(angaben.tageUeberfaellig()));

        // --- Superset des Auto-AB-Kontexts ---
        // Wenn der Inhaber die Mahn-Vorlage einfach von der AB übernimmt (oder
        // dieselben Standard-Textbausteine recycled), müssen alle dort üblichen
        // Platzhalter aufgelöst werden — sonst tauchen {{ZAHLUNGSZIEL}} oder
        // {{ANSPRECHPARTNER}} im fertigen PDF roh auf.
        //
        // Wichtig: DOKUMENTNUMMER zeigt bei Mahnungen auf die ANGEMAHNTE
        // Original-Rechnungsnummer, weil die V250-Mail-Templates dort die
        // Rechnungsnummer erwarten ("die Rechnung mit der Nummer
        // {{DOKUMENTNUMMER}}"). Die interne Mahnnummer steckt in {{MAHNNUMMER}}.
        ctx.put("DOKUMENTNUMMER", nullSafe(rechnung.getDokumentid()));
        ctx.put("RECHNUNGSNUMMER", nullSafe(rechnung.getDokumentid()));
        ctx.put("DOKUMENTTYP", typLabel);
        ctx.put("DATUM", heute.format(DATUM_FORMAT));
        ctx.put("LEISTUNGSDATUM", MahnungEntwurf.leistungVon(angemahnt).text());
        ctx.put("BETRAG", formatBetrag(rechnung.getOffenerBetrag()));
        ctx.put("BETREFF", typLabel + " — Rechnung " + nullSafe(rechnung.getDokumentid()));
        // Zahlungsziel = neue Mahn-Frist (so verstanden der Empfänger das Wort)
        long zielTage = ChronoUnit.DAYS.between(heute, neuesFaelligkeitsdatum);
        ctx.put("ZAHLUNGSZIEL_TAGE", String.valueOf(Math.max(0, zielTage)));
        ctx.put("ZAHLUNGSZIEL", neuesFaelligkeitsdatum.format(DATUM_FORMAT));
        // Eine Mahnung verlangt immer den vollen offenen Betrag
        ctx.putAll(SkontoTexte.leer());
        ctx.put("RECHNUNGSDATUM", rechnung.getRechnungsdatum() != null
                ? rechnung.getRechnungsdatum().format(DATUM_FORMAT) : "");
        // Original-Fälligkeit der angemahnten Rechnung
        ctx.put("FAELLIGKEITSDATUM", rechnung.getFaelligkeitsdatum() != null
                ? rechnung.getFaelligkeitsdatum().format(DATUM_FORMAT) : "");

        // Bezug = die offene Original-Rechnung
        ctx.put("BEZUGSDOKUMENT", nullSafe(rechnung.getDokumentid()));
        ctx.put("BEZUGSDOKUMENTNUMMER", nullSafe(rechnung.getDokumentid()));
        ctx.put("BEZUGSDOKUMENTTYP", "Rechnung");
        ctx.put("BEZUGSDOKUMENTDATUM", rechnung.getRechnungsdatum() != null
                ? rechnung.getRechnungsdatum().format(DATUM_FORMAT) : "");

        if (projekt != null)
        {
            ctx.put("PROJEKTNUMMER", nullSafe(projekt.getAuftragsnummer()));
            ctx.put("BAUVORHABEN", nullSafe(projekt.getBauvorhaben()));
        }
        else
        {
            ctx.put("PROJEKTNUMMER", "");
            ctx.put("BAUVORHABEN", "");
        }
        if (kunde != null)
        {
            ctx.put("KUNDENNAME", nullSafe(kunde.getName()));
            ctx.put("KUNDENNUMMER", nullSafe(kunde.getKundennummer()));
            ctx.put("KUNDENADRESSE", nullSafe(baueAdresseAusKunde(kunde)));
            ctx.put("ANSPRECHPARTNER", nullSafe(kunde.getAnsprechspartner()));
        }
        else
        {
            ctx.put("KUNDENNAME", "");
            ctx.put("KUNDENNUMMER", "");
            ctx.put("KUNDENADRESSE", "");
            ctx.put("ANSPRECHPARTNER", "");
        }
        // ANREDE + Anrede-Art: "{{ANREDE}} {{KUNDENNAME}}" wird in Mail und Textbausteinen zur Briefanrede.
        Briefanrede.inKontext(ctx, kunde != null ? kunde.anredeAnschreiben() : null);
        return ctx;
    }

    private static String baueAdresseAusKunde(Kunde kunde)
    {
        StringBuilder sb = new StringBuilder();
        if (kunde.getName() != null && !kunde.getName().isBlank()) sb.append(kunde.getName());
        if (kunde.getStrasse() != null && !kunde.getStrasse().isBlank())
        {
            if (sb.length() > 0) sb.append("\n");
            sb.append(kunde.getStrasse());
        }
        boolean plzOrt = (kunde.getPlz() != null && !kunde.getPlz().isBlank())
                || (kunde.getOrt() != null && !kunde.getOrt().isBlank());
        if (plzOrt)
        {
            if (sb.length() > 0) sb.append("\n");
            if (kunde.getPlz() != null) sb.append(kunde.getPlz()).append(" ");
            if (kunde.getOrt() != null) sb.append(kunde.getOrt());
        }
        return sb.length() == 0 ? "" : sb.toString();
    }

    static String formatBetrag(BigDecimal betrag)
    {
        if (betrag == null) return "";
        NumberFormat nf = NumberFormat.getCurrencyInstance(Locale.GERMANY);
        return nf.format(betrag);
    }

    static String nullSafe(String s) { return s == null ? "" : s; }
}
