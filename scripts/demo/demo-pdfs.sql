-- Demo: PDFs zu den Demo-Dokumenten. Gibt je Datei eine Zeile "Dateiname Base64" aus;
-- scripts/demo/einrichten.sh (pdfs_erzeugen) schreibt sie in die Upload-Ablage der App.
-- Läuft beim Laden der Demo-Daten; Zurücksetzen lädt alles frisch, also auch die PDFs.
--
-- Erzeugt werden nur Dateien, deren Name mit "demo-" beginnt (aus den Demo-SQL-Dateien):
--   Angebote, Auftragsbestätigungen, Rechnungen   ausgangs_geschaeftsdokument.pdf_dateiname
--   dieselben als E-Mail-Anhang                    attachments/demo-mail-…
--   Werkpläne und Aufmaßblätter                    projekt_dokument / anfrage_dokument "demo-plan-…"
--   Lieferantendokumente (Rechnung, Angebot, AB, Lieferschein)  lieferant_dokument "demo-lf-…",
--                                                  mit Positionen, wenn der Beleg welche hat
-- Nur in einer Demo-Datenbank (Kennzeichen demo.instanz), sonst gibt es keine Zeile aus.
--
-- Die PDFs sind bewusst schlicht: eine Seite, Standardschrift Helvetica, Text zeilenweise.

-- Eine einseitige PDF aus Textzeilen. "#" am Anfang = große fette Zeile, "!" = fett.
-- Tabulatoren trennen Spalten (2, 3 oder 5 Spalten an festen Positionen).
CREATE OR REPLACE FUNCTION pg_temp.demo_pdf(zeilen text[]) RETURNS bytea AS $f$
DECLARE
    inhalt text := '';
    y int := 790;
    z text;
    teile text[];
    xs int[];
    schrift text;
    groesse int;
    j int;
    objekte text[];
    pdf text := E'%PDF-1.4\n';
    xref text := '';
BEGIN
    FOREACH z IN ARRAY zeilen LOOP
        schrift := '/F1'; groesse := 10;
        IF left(z, 1) = '#' THEN schrift := '/F2'; groesse := 15; z := substr(z, 2);
        ELSIF left(z, 1) = '!' THEN schrift := '/F2'; z := substr(z, 2);
        END IF;
        teile := string_to_array(coalesce(z, ''), E'\t');
        xs := CASE coalesce(cardinality(teile), 0) WHEN 2 THEN '{56,400}' WHEN 3 THEN '{56,330,470}'
                                                   WHEN 5 THEN '{56,82,330,405,480}' ELSE '{56}' END;
        FOR j IN 1..least(coalesce(cardinality(teile), 0), cardinality(xs)) LOOP
            CONTINUE WHEN teile[j] = '';
            inhalt := inhalt || format(E'BT %s %s Tf %s %s Td (%s) Tj ET\n', schrift, groesse, xs[j], y,
                                       replace(replace(replace(teile[j], '\', '\\'), '(', '\('), ')', '\)'));
        END LOOP;
        y := y - CASE WHEN groesse > 10 THEN 24 ELSE 15 END;
        EXIT WHEN y < 40;
    END LOOP;
    objekte := ARRAY[
        '<< /Type /Catalog /Pages 2 0 R >>',
        '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
        '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R /F2 5 0 R >> >> /Contents 6 0 R >>',
        '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>',
        '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>',
        -- WIN1252 hat ein Byte je Zeichen: length() ist die Länge in Bytes
        format(E'<< /Length %s >>\nstream\n%sendstream', length(inhalt), inhalt)];
    FOR j IN 1..6 LOOP
        xref := xref || lpad(length(pdf)::text, 10, '0') || E' 00000 n \n';
        pdf := pdf || format(E'%s 0 obj\n%s\nendobj\n', j, objekte[j]);
    END LOOP;
    pdf := pdf || E'xref\n0 7\n0000000000 65535 f \n' || xref
           || format(E'trailer\n<< /Size 7 /Root 1 0 R >>\nstartxref\n%s\n', length(pdf)) || E'%%EOF\n';
    RETURN convert_to(pdf, 'WIN1252');
END
$f$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION pg_temp.demo_euro(betrag numeric) RETURNS text AS $f$
    SELECT translate(to_char(betrag, 'FM999,999,990.00'), ',.', '.,') || ' €';
$f$ LANGUAGE sql;

CREATE OR REPLACE FUNCTION pg_temp.demo_menge(menge numeric) RETURNS text AS $f$
    SELECT replace(trim_scale(menge)::text, '.', ',');
$f$ LANGUAGE sql;

CREATE OR REPLACE FUNCTION pg_temp.demo_briefkopf() RETURNS text[] AS $f$
    SELECT ARRAY['#' || firmenname, strasse || ' · ' || plz || ' ' || ort || ' · Tel. ' || telefon, '']
    FROM firmeninformation ORDER BY id LIMIT 1;
$f$ LANGUAGE sql;

-- Angebot, Auftragsbestätigung oder Rechnung
CREATE OR REPLACE FUNCTION pg_temp.demo_zeilen_dokument(p_id bigint) RETURNS text[] AS $f$
    SELECT pg_temp.demo_briefkopf()
        || array_remove(ARRAY[k.name, 'z. Hd. ' || k.ansprechspartner], NULL)
        || ARRAY[k.strasse, k.plz || ' ' || k.ort, '', '',
                 '!' || CASE d.typ WHEN 'ANGEBOT' THEN 'Angebot' WHEN 'AUFTRAGSBESTAETIGUNG' THEN 'Auftragsbestätigung'
                                   WHEN 'ABSCHLAGSRECHNUNG' THEN d.abschlags_nummer || '. Abschlagsrechnung'
                                   ELSE 'Rechnung' END || ' ' || d.dokument_nummer,
                 'Datum: ' || to_char(d.datum, 'DD.MM.YYYY') || E'\t' || 'Kundennummer: ' || k.kundennummer,
                 'Betreff: ' || coalesce(d.betreff, ''), '',
                 replace(replace(replace(coalesce(b.vor, ''), '</p><p>', ' '), '<p>', ''), '</p>', ''), '',
                 E'!Pos\tBezeichnung\tMenge\tEinzelpreis\tGesamt']
        || coalesce(b.positionen, '{}'::text[])
        || ARRAY['', E'\t\t\tNetto\t' || pg_temp.demo_euro(d.betrag_netto),
                 E'\t\t\tMwSt 19 %\t' || pg_temp.demo_euro(d.betrag_brutto - d.betrag_netto),
                 E'!\t\t\tGesamt\t' || pg_temp.demo_euro(d.betrag_brutto), '',
                 replace(replace(coalesce(b.nach, ''), '<p>', ''), '</p>', ''), '', '', '',
                 'Mustermann Metallbau GmbH · Musterbank · IBAN DE00 1234 5678 9012 3456 78',
                 'Beispielbeleg aus der Demo (scripts/demo), alle Angaben erfunden.']
    FROM ausgangs_geschaeftsdokument d
    JOIN kunde k ON k.id = d.kunde_id
    CROSS JOIN LATERAL (
        SELECT max(x->>'content') FILTER (WHERE x->>'textbausteinRolle' = 'VOR') AS vor,
               max(x->>'content') FILTER (WHERE x->>'textbausteinRolle' = 'NACH') AS nach,
               array_agg(concat_ws(E'\t', x->>'pos', left(x->>'title', 48),
                                   pg_temp.demo_menge((x->>'quantity')::numeric) || ' ' || (x->>'unit'),
                                   pg_temp.demo_euro((x->>'price')::numeric),
                                   pg_temp.demo_euro(round((x->>'quantity')::numeric * (x->>'price')::numeric, 2))) ORDER BY n)
                   FILTER (WHERE x->>'type' = 'SERVICE') AS positionen
        FROM jsonb_array_elements(d.positionen_json::jsonb->'blocks') WITH ORDINALITY AS e(x, n)
    ) b
    WHERE d.id = p_id;
$f$ LANGUAGE sql;

-- Werkplan oder Aufmaßblatt zu einem Projekt oder einer Anfrage
CREATE OR REPLACE FUNCTION pg_temp.demo_zeilen_plan(p_titel text, p_bauvorhaben text, p_kunde bigint, p_datum date,
                                                     p_beschreibung text, p_mengen text[]) RETURNS text[] AS $f$
    SELECT pg_temp.demo_briefkopf()
        || ARRAY['!' || p_titel, '', 'Bauvorhaben: ' || p_bauvorhaben,
                 'Kunde: ' || k.name || ', ' || k.strasse || ', ' || k.plz || ' ' || k.ort,
                 'Stand: ' || to_char(p_datum, 'DD.MM.YYYY'), '', '!Beschreibung']
        -- Beschreibung auf Zeilen von höchstens 95 Zeichen umbrechen (an Leerzeichen)
        || ARRAY(SELECT trim(m[1]) FROM regexp_matches(coalesce(p_beschreibung, ''), '(.{1,95})(\s|$)', 'g') AS m)
        || CASE WHEN cardinality(p_mengen) > 0 THEN ARRAY['', '!Mengen'] || p_mengen ELSE '{}'::text[] END
        || ARRAY['', 'Aufgenommen von Max Mustermann', '', 'Beispielbeleg aus der Demo (scripts/demo), alle Angaben erfunden.']
    FROM kunde k WHERE k.id = p_kunde;
$f$ LANGUAGE sql;

-- Ware auf einem Lieferantenbeleg mit ausgelesenen Positionen (demo-wareneingang.sql), Lieferscheine ohne Preise.
-- NULL, wenn der Beleg keine Positionen hat.
CREATE OR REPLACE FUNCTION pg_temp.demo_zeilen_ware(p_id bigint, p_typ text) RETURNS text[] AS $f$
    SELECT CASE WHEN p_typ = 'LIEFERSCHEIN' THEN
               ARRAY[E'!Pos\tBezeichnung\tMenge\tWerkstoff\tCharge'] || array_agg(concat_ws(E'\t', p.position_nr, w.text, w.menge,
                         coalesce(p.werkstoff, '-'), coalesce(p.charge, '-')) ORDER BY p.position_nr)
               || ARRAY['', '', 'Ware vollständig und ohne Mängel erhalten: ______________________']
           ELSE
               ARRAY[E'!Pos\tBezeichnung\tMenge\tEinzelpreis\tGesamt'] || array_agg(concat_ws(E'\t', p.position_nr, w.text, w.menge,
                         pg_temp.demo_euro(p.einzelpreis), pg_temp.demo_euro(p.gesamtpreis_netto)) ORDER BY p.position_nr)
               || (SELECT ARRAY['', E'\t\t\tNetto\t' || pg_temp.demo_euro(g.betrag_netto),
                                E'\t\t\tMwSt 19 %\t' || pg_temp.demo_euro(g.betrag_brutto - g.betrag_netto),
                                E'!\t\t\tGesamt\t' || pg_temp.demo_euro(g.betrag_brutto)]
                   FROM lieferant_geschaeftsdokument g WHERE g.id = p_id)
           END
    FROM lieferant_dokument_position p
    CROSS JOIN LATERAL (SELECT left(concat_ws(', ', p.bezeichnung, p.abmessung), 48) AS text,
                               pg_temp.demo_menge(p.menge) || ' ' || p.mengeneinheit AS menge) w
    WHERE p.geschaeftsdokument_id = p_id
    HAVING count(*) > 0;
$f$ LANGUAGE sql;

CREATE TEMP TABLE demo_pdf_datei (name text PRIMARY KEY, inhalt bytea NOT NULL) ON COMMIT PRESERVE ROWS;

INSERT INTO demo_pdf_datei
SELECT d.pdf_dateiname, pg_temp.demo_pdf(pg_temp.demo_zeilen_dokument(d.id))
FROM ausgangs_geschaeftsdokument d
WHERE d.pdf_dateiname LIKE 'demo-%' AND d.kunde_id IS NOT NULL;

INSERT INTO demo_pdf_datei
SELECT 'attachments/' || a.stored_filename, f.inhalt
FROM email_attachment a JOIN demo_pdf_datei f ON a.stored_filename = 'demo-mail-' || f.name
ON CONFLICT (name) DO NOTHING;

INSERT INTO demo_pdf_datei
SELECT pd.gespeicherter_dateiname,
       pg_temp.demo_pdf(pg_temp.demo_zeilen_plan(
           regexp_replace(pd.original_dateiname, '\.pdf$', ''), p.bauvorhaben, p.kunden_id, pd.upload_datum,
           p.kurzbeschreibung,
           ARRAY(SELECT format('%s: %s %s', pk.bezeichnung, pg_temp.demo_menge(pp.menge),
                               CASE pk.verrechnungseinheit WHEN 'LAUFENDE_METER' THEN 'm' ELSE 'Stück' END)
                 FROM projekt_produktkategorie pp JOIN produktkategorie pk ON pk.id = pp.produktkategorie_id
                 WHERE pp.projekt_id = p.id)))
FROM projekt_dokument pd JOIN projekt p ON p.id = pd.projekt
WHERE pd.gespeicherter_dateiname LIKE 'demo-plan-%';

INSERT INTO demo_pdf_datei
SELECT ad.gespeicherter_dateiname,
       pg_temp.demo_pdf(pg_temp.demo_zeilen_plan(regexp_replace(ad.original_dateiname, '\.pdf$', ''), a.bauvorhaben,
                                                 a.kunde_id, ad.upload_datum, a.kurzbeschreibung, NULL))
FROM anfrage_dokument ad JOIN anfrage a ON a.id = ad.anfrage_id
WHERE ad.gespeicherter_dateiname LIKE 'demo-plan-%';

-- Lieferantendokumente: Rechnungen, Angebote, Auftragsbestätigungen und Lieferscheine (die beiden
-- offenen Rechnungen liegen als echte PDFs in scripts/demo/belege/). Lieferscheine ohne Preise.
INSERT INTO demo_pdf_datei
SELECT ld.gespeicherter_dateiname,
       pg_temp.demo_pdf(ARRAY['#' || l.lieferantenname, l.strasse || ' · ' || l.plz || ' ' || l.ort, '',
                              'Mustermann Metallbau GmbH', 'Musterstraße 1', '12345 Musterstadt', '', '',
                              '!' || CASE ld.typ WHEN 'ANGEBOT' THEN 'Angebot' WHEN 'AUFTRAGSBESTAETIGUNG' THEN 'Auftragsbestätigung'
                                                 WHEN 'LIEFERSCHEIN' THEN 'Lieferschein' ELSE 'Rechnung' END
                                  || ' ' || g.dokument_nummer,
                              'Datum: ' || to_char(g.dokument_datum, 'DD.MM.YYYY') || E'\t' || CASE ld.typ
                                  WHEN 'ANGEBOT' THEN 'Gültig bis: ' || to_char(g.dokument_datum + 30, 'DD.MM.YYYY')
                                  WHEN 'AUFTRAGSBESTAETIGUNG' THEN 'Liefertermin: ' || coalesce(to_char(g.liefertermin, 'DD.MM.YYYY'), 'folgt')
                                  WHEN 'LIEFERSCHEIN' THEN 'Geliefert am: ' || to_char(g.dokument_datum, 'DD.MM.YYYY')
                                  ELSE 'Zahlbar bis: ' || to_char(g.zahlungsziel, 'DD.MM.YYYY') END,
                              'Kommission: ' || coalesce(p.bauvorhaben, g.bestellnummer, an.kostenstelle, '-'), '']
                        || CASE WHEN ware.zeilen IS NOT NULL THEN ware.zeilen
                           WHEN ld.typ = 'LIEFERSCHEIN' THEN
                               ARRAY[E'!Bezeichnung\t\tMenge', coalesce(an.beschreibung, w.ware) || E'\t\tlaut Bestellung', '', '',
                                     'Ware vollständig und ohne Mängel erhalten: ______________________']
                           ELSE
                               ARRAY[E'!Bezeichnung\t\tBetrag', coalesce(an.beschreibung, w.ware) || E'\t\t' || pg_temp.demo_euro(g.betrag_netto),
                                     '', E'\tNetto\t' || pg_temp.demo_euro(g.betrag_netto),
                                     E'\tMwSt 19 %\t' || pg_temp.demo_euro(g.betrag_brutto - g.betrag_netto),
                                     E'!\tGesamt\t' || pg_temp.demo_euro(g.betrag_brutto)]
                           END
                        || ARRAY['', '', 'Beispielbeleg aus der Demo (scripts/demo), alle Angaben erfunden.'])
FROM lieferant_dokument ld
JOIN lieferanten l ON l.id = ld.lieferant_id
JOIN lieferant_geschaeftsdokument g ON g.id = ld.id
CROSS JOIN LATERAL (SELECT CASE l.lieferantenname
                               WHEN 'Stahlhandel Beispiel KG' THEN 'Flachstahl, Rohre und Bleche'
                               WHEN 'Verzinkerei Probe' THEN 'Feuerverzinken und Pulverbeschichten'
                               WHEN 'Schrauben Muster GmbH' THEN 'Schwerlastanker und Befestigungsmaterial'
                               WHEN 'Glas Exempel GmbH' THEN 'VSG 2 x 8 mm nach Maß, Kanten poliert'
                               WHEN 'Werkzeug & Gase Muster GmbH' THEN 'Schweißgas, Werkzeug und Verbrauchsmaterial'
                               ELSE 'Lieferung' END AS ware) w
-- Eine Zeile je Dokument, auch bei Aufteilung (Auftrag + Lager): Texte zusammen, Kommission vom Auftrag
LEFT JOIN LATERAL (SELECT string_agg(a.beschreibung, ' sowie ' ORDER BY a.projekt_id NULLS LAST, a.id) AS beschreibung,
                          (array_agg(a.projekt_id ORDER BY a.projekt_id NULLS LAST, a.id))[1] AS projekt_id,
                          (array_agg(k.name ORDER BY a.projekt_id NULLS LAST, a.id))[1] AS kostenstelle
                   FROM lieferant_dokument_projekt_anteil a
                   LEFT JOIN firma_kostenstelle k ON k.id = a.kostenstelle_id
                   WHERE a.dokument_id = ld.id) an ON true
LEFT JOIN projekt p ON p.id = an.projekt_id
CROSS JOIN LATERAL (SELECT pg_temp.demo_zeilen_ware(ld.id, ld.typ) AS zeilen) ware
WHERE ld.gespeicherter_dateiname LIKE 'demo-lf-%'
ON CONFLICT (name) DO NOTHING;

-- Dateigröße für die Dateiliste
UPDATE projekt_dokument pd SET dateigroesse = octet_length(f.inhalt)
FROM demo_pdf_datei f WHERE f.name = pd.gespeicherter_dateiname;
UPDATE anfrage_dokument ad SET dateigroesse = octet_length(f.inhalt)
FROM demo_pdf_datei f WHERE f.name = ad.gespeicherter_dateiname;
UPDATE email_attachment a SET size_bytes = octet_length(f.inhalt)
FROM demo_pdf_datei f WHERE f.name = 'attachments/' || a.stored_filename;

SELECT f.name, translate(encode(f.inhalt, 'base64'), E'\n', '')
FROM demo_pdf_datei f
WHERE EXISTS (SELECT 1 FROM system_setting WHERE setting_key = 'demo.instanz' AND setting_value = 'erp-demo')
ORDER BY f.name;
