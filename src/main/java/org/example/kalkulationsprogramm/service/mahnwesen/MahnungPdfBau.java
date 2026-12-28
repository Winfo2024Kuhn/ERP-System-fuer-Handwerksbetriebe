package org.example.kalkulationsprogramm.service.mahnwesen;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Textbaustein;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.service.AutoAuftragsbestaetigungVersandService;
import org.example.kalkulationsprogramm.service.AutoAuftragsbestaetigungVersandService.VorlagenDaten;
import org.example.kalkulationsprogramm.service.FormularTemplateService;
import org.example.kalkulationsprogramm.service.FormularTextbausteinDefaultService;
import org.example.kalkulationsprogramm.service.RechnungPdfService;
import org.example.kalkulationsprogramm.service.RechnungPdfService.ContentBlockDto;
import org.example.kalkulationsprogramm.service.RechnungPdfService.KopfdatenDto;
import org.example.kalkulationsprogramm.service.RechnungPdfService.LayoutDto;
import org.example.kalkulationsprogramm.service.RechnungPdfService.RechnungDto;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Baut das PDF einer Mahnung – eine Quelle für Mahnlauf und Druck. Speichert und verschickt nichts. */
@Component
@RequiredArgsConstructor
@Slf4j
public class MahnungPdfBau
{
    private final AusgangsGeschaeftsDokumentRepository ausgangsGeschaeftsDokumentRepository;
    private final RechnungPdfService rechnungPdfService;
    private final FormularTemplateService formularTemplateService;
    private final FormularTextbausteinDefaultService formularTextbausteinDefaultService;

    /** Lädt das Ausgangsdokument der Rechnung (einmal je Mahnung) und füllt die Platzhalter. */
    public MahnungEntwurf entwurf(MahnungAngaben angaben)
    {
        AusgangsGeschaeftsDokument angemahnt = ausgangsGeschaeftsDokumentRepository
                .findByDokumentNummer(angaben.rechnung().getDokumentid()).orElse(null);
        return new MahnungEntwurf(angaben, angemahnt, MahnPlatzhalter.kontext(angaben, angemahnt));
    }

    /**
     * Rendert das Mahn-PDF. Lädt — analog zur Auto-Auftragsbestätigung —
     * die im Formularwesen für die jeweilige Mahnstufe zugewiesene Vorlage
     * (Briefkopf-Hintergrundbild + FormBlocks für Adresse / Datum / Logo /…)
     * und die zugewiesenen Standard-Textbausteine (Vor- und Nachtexte mit
     * Platzhalter-Auflösung).
     *
     * <p>Im Leistungsbereich werden bewusst <strong>keine
     * Positionen</strong> übernommen — stattdessen kommt die Forderungs-
     * Box (Rechnungsnr / Datum / Tage überfällig / offener Betrag) zwischen
     * Vor- und Nachtexte. So bleibt die Mahnung schlank und verweist nur
     * auf die offene Original-Rechnung.</p>
     *
     * <p>Wenn keine Vorlage zugeordnet ist, fallback auf das Standard-Layout
     * mit hartcodierten Mahn-Texten — damit der Versand auch ohne
     * Konfiguration funktioniert.</p>
     */
    public byte[] pdf(MahnungEntwurf entwurf)
    {
        MahnungAngaben angaben = entwurf.angaben();
        ProjektGeschaeftsdokument rechnung = angaben.rechnung();
        String typLabel = angaben.label();
        Map<String, String> ctx = entwurf.platzhalter();
        KopfdatenDto kopfdaten = new KopfdatenDto(
                angaben.nummer(),
                angaben.datum(),
                entwurf.leistung(),
                ctx.getOrDefault("KUNDENNAME", ""),
                ctx.getOrDefault("KUNDENADRESSE", ""),
                typLabel + " — Rechnung " + MahnPlatzhalter.nullSafe(rechnung.getDokumentid()),
                ctx.getOrDefault("KUNDENNUMMER", ""),
                typLabel,
                rechnung.getDokumentid(),
                ctx.getOrDefault("PROJEKTNUMMER", ""),
                ctx.getOrDefault("BAUVORHABEN", ""),
                "Rechnung",
                rechnung.getRechnungsdatum() != null
                        ? rechnung.getRechnungsdatum().format(MahnPlatzhalter.DATUM_FORMAT) : null,
                null);

        String templateName = ladeTemplateName(typLabel).orElse(null);
        VorlagenDaten vorlage = ladeVorlagenDaten(templateName);
        List<ContentBlockDto> blocks = baueContentBlocks(entwurf, templateName);

        LayoutDto layout = vorlage.formBlocks().isEmpty()
                ? RechnungPdfService.getDefaultLayout()
                : RechnungPdfService.createLayoutFromFormBlocks(vorlage.formBlocks(), 595f, 842f);

        RechnungDto dto = new RechnungDto(
                layout,
                kopfdaten,
                blocks,
                vorlage.formBlocks(),               // Adresse / Datum / Dokumentnummer / Logo …
                null,                                // Schlusstext: kommt aus Textbaustein-Defaults
                vorlage.backgroundImagePage1(),      // Briefkopf-Bild Seite 1
                vorlage.backgroundImagePage2(),      // Briefkopf-Bild Folgeseiten
                null,                                // kein globaler Rabatt
                null,                                // kein Abrechnungsverlauf
                null,                                // kein Betrag-Override — der Summen-Block wird
                                                     // bei Mahnungen ohnehin unterdrückt (RechnungSummenPdf)
                null,
                entwurf.steuer());
        return rechnungPdfService.generatePdfBytes(dto);
    }

    /**
     * Setzt Vor- und Nachtexte aus den im Formularwesen zugewiesenen
     * Standard-Textbausteinen für die jeweilige Mahnstufe zusammen — und
     * fügt zwischen ihnen die Forderungs-Box ein. Im Leistungsbereich
     * werden bewusst keine Positionen übernommen.
     *
     * <p>Wenn keine Vorlage zugeordnet ist oder das Laden der Defaults
     * fehlschlägt, fallback auf hartcodierte Anrede + Einleitung + Schluss
     * — damit der Versand auch ohne Konfiguration funktioniert.</p>
     */
    private List<ContentBlockDto> baueContentBlocks(MahnungEntwurf entwurf, String templateName)
    {
        MahnungAngaben angaben = entwurf.angaben();
        ProjektGeschaeftsdokument rechnung = angaben.rechnung();
        String typLabel = angaben.label();
        long tageUeberfaellig = angaben.tageUeberfaellig();
        LocalDate neuesFaelligkeitsdatum = angaben.faelligAm();
        Map<String, String> ctx = entwurf.platzhalter();
        List<ContentBlockDto> result = new ArrayList<>();
        FormularTextbausteinDefaultService.DefaultsForDokumenttyp defaults = null;
        if (templateName != null)
        {
            try
            {
                defaults = formularTextbausteinDefaultService.loadForDokumenttyp(templateName, typLabel);
            }
            catch (Exception e)
            {
                log.warn("Standard-Textbausteine fuer Mahnstufe '{}' konnten nicht geladen werden: {}",
                        typLabel, e.getMessage());
            }
        }

        if (defaults != null && !defaults.vortexte().isEmpty())
        {
            for (Textbaustein tb : defaults.vortexte()) result.add(textbausteinAlsBlock(tb, ctx));
        }
        else
        {
            // Fallback wenn keine Textbausteine: hartkodierter Anrede + Einleitung
            result.add(textBlock(MahnTexte.anrede(ctx)));
            result.add(textBlock(MahnTexte.einleitung(typLabel, rechnung, tageUeberfaellig)));
        }

        // Forderungs-Box ist immer dabei — sie ist der Mahn-spezifische Kern
        result.add(textBlock(MahnTexte.forderung(rechnung, tageUeberfaellig, neuesFaelligkeitsdatum)));

        if (defaults != null && !defaults.nachtexte().isEmpty())
        {
            for (Textbaustein tb : defaults.nachtexte()) result.add(textbausteinAlsBlock(tb, ctx));
        }
        else
        {
            result.add(textBlock(MahnTexte.schluss(typLabel, neuesFaelligkeitsdatum, angaben.perPost())));
        }
        return result;
    }

    /**
     * Liefert den Namen der im Formularwesen für die Mahnstufe zugewiesenen
     * Vorlage. Symmetrisch zum {@code AutoAuftragsbestaetigungVersandService}.
     *
     * <p>Fallback auf die Vorlage von "Rechnung", weil Inhaber im Formularwesen
     * typischerweise nur eine globale Briefpapier-Vorlage explizit zuordnen
     * (oft an "Rechnung") und darunter die Default-Textbausteine für alle
     * Dokumenttypen pflegen. Ohne diesen Fallback bleibt das Mahn-PDF ohne
     * Vor-/Nachtexte, weil keine Mahnstufen-spezifische Zuordnung existiert.</p>
     */
    Optional<String> ladeTemplateName(String typLabel)
    {
        Optional<String> direkt = ladeTemplateNameFuer(typLabel);
        if (direkt.isPresent()) return direkt;
        return ladeTemplateNameFuer("Rechnung");
    }

    private Optional<String> ladeTemplateNameFuer(String dokumenttypLabel)
    {
        try
        {
            return formularTemplateService.getPreferredTemplateForDokumenttyp(dokumenttypLabel, null);
        }
        catch (Exception e)
        {
            log.warn("Vorlagenzuordnung fuer '{}' konnte nicht ermittelt werden: {}",
                    dokumenttypLabel, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Lädt die Vorlage und parst Briefkopf-Bilder + FormBlocks. Bei Fehlern
     * fallback auf eine leere Vorlage — die PDF wird dann ohne Briefkopf
     * gerendert (Versand-Erfolg vor Optik).
     */
    private VorlagenDaten ladeVorlagenDaten(String templateName)
    {
        if (templateName == null || templateName.isBlank()) return VorlagenDaten.leer();
        try
        {
            FormularTemplateService.NamedTemplateData data = formularTemplateService.loadNamedTemplate(templateName);
            return AutoAuftragsbestaetigungVersandService.parseVorlagenHtml(data.html());
        }
        catch (Exception e)
        {
            log.warn("Vorlage '{}' konnte nicht geladen werden, Mahn-PDF ohne Briefkopf: {}",
                    templateName, e.getMessage());
            return VorlagenDaten.leer();
        }
    }

    private static ContentBlockDto textbausteinAlsBlock(Textbaustein tb, Map<String, String> ctx)
    {
        String html = AutoAuftragsbestaetigungVersandService.aufloesePlatzhalter(
                tb.getHtml() != null ? tb.getHtml() : "", ctx);
        return new ContentBlockDto("TEXT", html, false, 10,
                null, null, null, null, null, null, null, false, null, null, null);
    }

    private static ContentBlockDto textBlock(String html)
    {
        return new ContentBlockDto("TEXT", html, false, 10,
                null, null, null, null, null, null, null, false, null, null, null);
    }
}
