-- Demo: Rechnungen auf Kostenstellen (Teil nach demo-einkauf.sql, nur wenn Teil 1 in derselben
-- psql-Sitzung geladen hat). Was keinem Auftrag gehört, kommt auf die Kostenstellen aus
-- demo-daten.sql, vom 1. Januar des Vorjahres bis vor ein paar Tagen, alle bezahlt:
--   Werkstatt & Verbrauch        monatlich Schweißgas, Draht und Scheiben (Werkzeug & Gase Muster)
--   Werkzeug & Maschinenpflege   alle zwei Monate Werkzeug und Ersatzteile (Werkzeug & Gase Muster)
--   Neue Maschinen               eine Säulenbohrmaschine im März des Vorjahres, auf 5 Jahre verteilt
--   Lager & Kleinteile           vierteljährlich Schrauben und Dübel auf Vorrat (Schrauben Muster)
-- Dazu werden die Schrauben-Rechnungen der Regie-Aufträge aus demo-jahr.sql aufgeteilt: Jede
-- zweite enthält zusätzlich Vorrat fürs Lager, der Teil geht auf die Kostenstelle, der Rest bleibt
-- beim Auftrag (Rechnung teils Projekt, teils Kostenstelle).
-- Die Rechnungen zählen in der Erfolgsanalyse als Einkauf, die drei Fixkosten-Stellen als laufende
-- Kosten im Stundensatz-Rechner. Jeder Anteil trägt sein Startjahr (Jahr der Rechnung) wie bei einer
-- Zuordnung in der App; ohne Startjahr zählte der Rechner ihn in jedem Jahr. Die PDFs erzeugt
-- demo-pdfs.sql (Dateiname demo-lf-…).

DO $$
DECLARE
    start CONSTANT date := make_date(EXTRACT(YEAR FROM CURRENT_DATE)::int - 1, 1, 1);
    bis CONSTANT date := CURRENT_DATE - 3;
    werkzeug_texte CONSTANT text[] := ARRAY[
        'Akku-Bohrschrauber, Bohrer- und Bitsatz', 'Ersatzteile Bandsäge, Sägebänder',
        'Schweißbrenner, Düsen und Kontaktrohre', 'Winkelschleifer 230 mm', 'Wartung Schweißgeräte',
        'Gewindebohrer und Stufenbohrer', 'Messwerkzeug, Wasserwaagen, Laser'];
    lf_werkzeug bigint; lf_schrauben bigint;
    ks_werkstatt bigint; ks_werkzeug bigint; ks_maschinen bigint; ks_lager bigint;
    mo date; n int := 0;
    r record;
    dok bigint;
    anz_geteilt int;
BEGIN
    IF current_setting('demo.geladen', true) IS DISTINCT FROM 'ja' THEN
        RAISE NOTICE 'Teil 1 der Demo-Daten wurde nicht geladen, die Kostenstellen-Rechnungen werden nicht angelegt.';
        RETURN;
    END IF;

    SELECT id INTO STRICT lf_werkzeug FROM lieferanten WHERE lieferantenname = 'Werkzeug & Gase Muster GmbH';
    SELECT id INTO STRICT lf_schrauben FROM lieferanten WHERE lieferantenname = 'Schrauben Muster GmbH';
    SELECT id INTO STRICT ks_werkstatt FROM firma_kostenstelle WHERE name = 'Werkstatt & Verbrauch';
    SELECT id INTO STRICT ks_werkzeug FROM firma_kostenstelle WHERE name = 'Werkzeug & Maschinenpflege';
    SELECT id INTO STRICT ks_maschinen FROM firma_kostenstelle WHERE name = 'Neue Maschinen';
    SELECT id INTO STRICT ks_lager FROM firma_kostenstelle WHERE name = 'Lager & Kleinteile';

    CREATE TEMP TABLE demo_ks_rechnung (lieferant bigint, nummer text, datum date, netto numeric, kostenstelle bigint,
                                        inhalt text, streckung int, lager boolean) ON COMMIT DROP;
    FOR mo IN SELECT g::date FROM generate_series(start, date_trunc('month', bis), interval '1 month') AS g LOOP
        n := n + 1;
        -- Schweißgas und Verbrauch, Anfang des Monats
        INSERT INTO demo_ks_rechnung
        SELECT lf_werkzeug, 'WG-' || to_char(mo, 'YYMM'), mo + 4, 360 + (n * 37) % 110, ks_werkstatt,
               'Schweißgas (Mischgas, Argon), Draht, Trenn- und Schleifscheiben', 1, false
        WHERE mo + 4 <= bis;
        -- Werkzeug und Ersatzteile, jeden zweiten Monat
        INSERT INTO demo_ks_rechnung
        SELECT lf_werkzeug, 'WG-W-' || (300 + n), mo + 19, 240 + (n * 113) % 430, ks_werkzeug,
               werkzeug_texte[1 + (n / 2) % array_length(werkzeug_texte, 1)], 1, false
        WHERE n % 2 = 1 AND mo + 19 <= bis;
        -- Lager-Vorrat, jedes Quartal
        INSERT INTO demo_ks_rechnung
        SELECT lf_schrauben, 'SM-L-' || (40 + n), mo + 8, 520 + (n * 61) % 180, ks_lager,
               'Schrauben, Muttern, Dübel und Scheiben auf Vorrat', 1, true
        WHERE EXTRACT(MONTH FROM mo)::int IN (1, 4, 7, 10) AND mo + 8 <= bis;
    END LOOP;
    -- Neue Säulenbohrmaschine im März des Vorjahres, über fünf Jahre verteilt
    INSERT INTO demo_ks_rechnung
    VALUES (lf_werkzeug, 'WG-M-118', start + 70, 6400, ks_maschinen,
            'Säulenbohrmaschine mit Kreuztisch, Lieferung und Aufstellung', 5, false);

    FOR r IN SELECT * FROM demo_ks_rechnung ORDER BY datum, nummer LOOP
        INSERT INTO lieferant_dokument (lieferant_id, typ, original_dateiname, gespeicherter_dateiname,
                                        upload_datum, ausgeblendet, version)
        VALUES (r.lieferant, 'RECHNUNG', 'Rechnung ' || r.nummer || '.pdf', 'demo-lf-' || r.nummer || '.pdf',
                r.datum + time '08:40', false, 0)
        RETURNING id INTO dok;
        INSERT INTO lieferant_geschaeftsdokument (id, dokument_nummer, dokument_datum, betrag_netto, betrag_brutto,
                                                  mwst_satz, zahlungsziel, bezahlt, bezahlt_am, bereits_gezahlt,
                                                  genehmigt, lagerbestellung, manuelle_pruefung_erforderlich,
                                                  verifiziert, mit_skonto, datenquelle, analysiert_am)
        VALUES (dok, r.nummer, r.datum, r.netto, round(r.netto * 1.19, 2), 0.1900, r.datum + 14,
                true, least(r.datum + 10, CURRENT_DATE - 1), true, true, r.lager, false, true, false, 'MANUELL', r.datum + time '08:45');
        INSERT INTO lieferant_dokument_projekt_anteil (dokument_id, kostenstelle_id, absoluter_betrag, berechneter_betrag,
                                                       streckung_jahre, streckung_start_jahr, beschreibung, zugeordnet_am)
        VALUES (dok, r.kostenstelle, r.netto, r.netto, r.streckung, EXTRACT(YEAR FROM r.datum)::int, r.inhalt,
                (r.datum + 1) + time '10:00');
    END LOOP;

    -- Jede zweite Schrauben-Rechnung der Regie-Aufträge: zusätzlich Vorrat fürs Lager
    -- (demo-jahr.sql nummeriert sie SM-500 + laufende Nummer, also SM-5xx bei unter 100 Aufträgen)
    WITH auswahl AS (
        SELECT g.id, row_number() OVER (ORDER BY g.dokument_datum, g.id) AS nr,
               90 + (row_number() OVER (ORDER BY g.dokument_datum, g.id) * 17) % 70 AS vorrat
        FROM lieferant_geschaeftsdokument g JOIN lieferant_dokument d ON d.id = g.id
        WHERE d.gespeicherter_dateiname LIKE 'demo-lf-SM-5%' AND d.typ = 'RECHNUNG'
    ), geteilt AS (
        UPDATE lieferant_geschaeftsdokument g
        SET betrag_netto = g.betrag_netto + a.vorrat, betrag_brutto = round((g.betrag_netto + a.vorrat) * 1.19, 2)
        FROM auswahl a WHERE a.id = g.id AND a.nr % 2 = 0
        RETURNING g.id, a.vorrat, g.dokument_datum
    )
    INSERT INTO lieferant_dokument_projekt_anteil (dokument_id, kostenstelle_id, absoluter_betrag, berechneter_betrag,
                                                   streckung_jahre, streckung_start_jahr, beschreibung, zugeordnet_am)
    SELECT t.id, ks_lager, t.vorrat, t.vorrat, 1, EXTRACT(YEAR FROM t.dokument_datum)::int,
           'Schrauben und Dübel auf Vorrat', (t.dokument_datum + 1) + time '10:05'
    FROM geteilt t;
    GET DIAGNOSTICS anz_geteilt = ROW_COUNT;

    RAISE NOTICE 'Kostenstellen geladen: % Rechnungen auf Kostenstellen, % Rechnungen zwischen Auftrag und Lager aufgeteilt.',
        (SELECT count(*) FROM demo_ks_rechnung), anz_geteilt;
END $$;
