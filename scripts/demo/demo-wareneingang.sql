-- Demo: Wareneingang (Teil nach demo-einkauf.sql, nur wenn Teil 1 in derselben psql-Sitzung geladen hat).
-- Schaltet die erweiterte Wareneingangskontrolle ein, erlaubt allen Abteilungen Lieferscheine und legt je Fall
-- Auftragsbestätigung, Lieferschein und Rechnung mit Positionen an. Was welcher Stand bedeutet, steht in
-- docs/WARENEINGANG_BUERO.md; dass die Fälle dazu passen, prüft DemoWareneingangPostgresTest.
--
--   Lieferschein   Stand                  Was man sieht
--   SB-LS-77930    noch nicht kontrolliert  von heute, alles wie bestellt: am Handy (Max Mustermann) vorführen
--   SM-LS-795      noch nicht kontrolliert  von heute, 150 von 200 Schrauben: Rest kommt noch
--   SB-LS-77901    Reklamation offen      8 von 10 Rohren da, mit Foto; Rechnung SB-24630 zurückgestellt.
--                                         Der Vorführfall: „Mangel klären“, danach ist die Rechnung frei
--   SB-LS-77866    Geklärt                zwei verbogene Flachstähle, 2 Fotos, Gutschrift; Rechnung SB-24588 frei
--   SM-LS-772      Teillieferung          60 von 100 Ankern, Rechnung SM-772 über 100: zurückgestellt, Ware fehlt
--   SB-LS-77820    Teillieferung          erste Lieferung, 5 von 8 Profilen
--   SB-LS-77852    In Ordnung             zweite Lieferung, die übrigen 3; Rechnung SB-24540 frei
--   SB-LS-77840    In Ordnung             falsche Menge gemeldet, im Büro mit Grund berichtigt; SB-24571 frei
--
-- Prüfer-Nachweis (EN 1090): Projekt „Neubau Wohnanlage Hafen, Haus B“, Reiter „Wareneingang“. Die Rechnungen sind
-- dem Projekt zugeordnet (SM-772 dem Zaun Bauhof), damit unter „Rechnung zuordnen“ weiter nur SB-24518 und VZ-8231
-- stehen. Zusammen kosten sie gut 2.100 € netto; demo-zeiten-auffuellen.sql bucht entsprechend weniger Stunden.
-- Die vier Lieferscheine aus demo-einkauf.sql bekommen Positionen und eine Kontrolle ohne Mangel, sonst stünden sie
-- als „noch nicht kontrolliert“ und leer in der Liste. Ihre Beträge bleiben.
-- PDFs aus demo-pdfs.sql (mit den Positionen von hier), Fotos aus scripts/demo/bilder/ (kopiert einrichten.sh).

-- Arbeitstag vor so vielen Tagen; am Wochenende und an Feiertagen der letzte davor
CREATE OR REPLACE FUNCTION pg_temp.demo_werktag(p_vor_tagen int) RETURNS date AS $f$
    SELECT max(g)::date
    FROM generate_series(CURRENT_DATE - p_vor_tagen - 14, CURRENT_DATE - p_vor_tagen, interval '1 day') AS g
    WHERE EXTRACT(ISODOW FROM g) <= 5 AND NOT EXISTS (SELECT 1 FROM feiertag f WHERE f.datum = g::date AND f.aktiv);
$f$ LANGUAGE sql;

CREATE OR REPLACE FUNCTION pg_temp.demo_beleg_id(p_nummer text) RETURNS bigint AS $f$
    SELECT g.id FROM lieferant_geschaeftsdokument g WHERE g.dokument_nummer = p_nummer;
$f$ LANGUAGE sql;

-- Position auf einem Lieferantenbeleg; Suchtext wie PositionsSuchtext im Programm
CREATE OR REPLACE FUNCTION pg_temp.demo_beleg_position(
        p_beleg bigint, p_nr int, p_art text, p_artikelnummer text, p_text text, p_werkstoff text, p_abmessung text,
        p_charge text, p_menge numeric, p_einheit text, p_preis numeric) RETURNS void AS $f$
    INSERT INTO lieferant_dokument_position (geschaeftsdokument_id, position_nr, positions_art, externe_artikelnummer,
                                             bezeichnung, werkstoff, abmessung, charge, menge, mengeneinheit,
                                             einzelpreis, preiseinheit, gesamtpreis_netto, suchtext)
    VALUES (p_beleg, p_nr, p_art, p_artikelnummer, p_text, p_werkstoff, p_abmessung, p_charge, p_menge, p_einheit,
            p_preis, CASE WHEN p_preis IS NOT NULL THEN p_einheit END, round(p_menge * p_preis, 2),
            regexp_replace(lower(concat_ws(' ', p_text, p_artikelnummer, p_werkstoff, p_charge, p_abmessung)),
                           '(?<=\d)\s*x\s*(?=\d)', 'x', 'g'));
$f$ LANGUAGE sql;

DO $$
DECLARE
    b record;
    k record;
    foto record;
    dok bigint;
    kontrolle bigint;
    reklamation bigint;
    bild bigint;
BEGIN
    IF current_setting('demo.geladen', true) IS DISTINCT FROM 'ja' THEN
        RAISE NOTICE 'Teil 1 der Demo-Daten wurde nicht geladen, Wareneingang wird nicht angelegt.';
        RETURN;
    END IF;

    INSERT INTO system_setting (setting_key, setting_value, beschreibung)
    VALUES ('wareneingang.erweiterte-kontrolle', 'true', 'Demo: Wareneingangskontrolle eingeschaltet')
    ON CONFLICT (setting_key) DO UPDATE SET setting_value = excluded.setting_value;

    -- Ohne dieses Recht zeigt die Handy-App „Ware angekommen“ nicht an
    INSERT INTO abteilung_dokument_berechtigung (abteilung_id, dokument_typ, darf_sehen, darf_scannen)
    SELECT id, 'LIEFERSCHEIN', true, true FROM abteilung
    ON CONFLICT (abteilung_id, dokument_typ) DO UPDATE SET darf_sehen = true, darf_scannen = true;

    -- Bestellte Ware je Vorgang; dieselben Zeilen stehen auf Auftragsbestätigung und Rechnung ----------------------
    CREATE TEMP TABLE demo_we_ware (vorgang text, nr int, artikelnummer text, text text, werkstoff text, abmessung text,
                                    menge numeric, einheit text, preis numeric, art text DEFAULT 'WARE') ON COMMIT DROP;
    INSERT INTO demo_we_ware (vorgang, nr, artikelnummer, text, werkstoff, abmessung, menge, einheit, preis) VALUES
        ('passt', 1, 'FL-5005', 'Flachstahl 50 x 5 mm', 'S235JR', 'Länge 6000 mm', 12, 'Stk', 13.90),
        ('passt', 2, 'WI-4004', 'Winkelstahl 40 x 40 x 4 mm', 'S235JR', 'Länge 6000 mm', 8, 'Stk', 17.20),
        ('weniger', 1, 'SK-1240', 'Sechskantschraube M12 x 40, verzinkt', '8.8', NULL, 200, 'Stk', 0.38),
        ('weniger', 2, 'MU-12', 'Sechskantmutter M12, verzinkt', '8', NULL, 200, 'Stk', 0.14),
        ('weniger', 3, 'SB-12', 'Unterlegscheibe M12, verzinkt', NULL, NULL, 400, 'Stk', 0.06),
        ('rohre', 1, 'RR-6029', 'Rundrohr 60,3 x 2,9 mm', 'S235JRH', 'Länge 3000 mm', 10, 'Stk', 34.50),
        ('rohre', 2, 'FL-4010', 'Flachstahl 40 x 10 mm', 'S235JR', 'Länge 4000 mm', 6, 'Stk', 19.40),
        ('verbogen', 1, 'FL-8010', 'Flachstahl 80 x 10 mm', 'S235JR', 'Länge 3000 mm', 15, 'Stk', 26.00),
        ('verbogen', 2, 'WI-5005', 'Winkelstahl 50 x 50 x 5 mm', 'S235JR', 'Länge 6000 mm', 4, 'Stk', 24.60),
        ('anker', 1, 'SA-12110', 'Schwerlastanker M12 x 110, verzinkt', NULL, NULL, 100, 'Stk', 3.10),
        ('anker', 2, 'SB-12', 'Unterlegscheibe M12, verzinkt', NULL, NULL, 100, 'Stk', 0.12),
        ('profile', 1, 'UP-100', 'U-Profil UPE 100', 'S355J2', 'Länge 6000 mm', 8, 'Stk', 78.00),
        ('stangen', 1, 'RS-16', 'Rundstahl 16 mm', 'S235JR', 'Länge 6000 mm', 12, 'Stk', 9.80),
        ('stangen', 2, 'FL-6008', 'Flachstahl 60 x 8 mm', 'S235JR', 'Länge 6000 mm', 5, 'Stk', 23.50),
        -- Vorgänge aus demo-einkauf.sql: Summe = Betrag der Auftragsbestätigung bzw. Rechnung dort
        ('lindenhof', 1, 'FL-4010', 'Flachstahl 40 x 10 mm', 'S235JR', NULL, 96, 'm', 4.85),
        ('lindenhof', 2, 'RR-4226', 'Rundrohr 42,4 x 2,6 mm', 'S235JRH', NULL, 72, 'm', 9.40),
        ('lindenhof', 3, 'LB-30', 'Lochblech 3 mm, Rv 5-8', 'S235JR', NULL, 18, 'Stk', 46.50),
        ('lindenhof', 4, 'UP-140', 'U-Profil UPE 140', 'S235JR', NULL, 24, 'm', 21.30),
        ('verzinken', 1, NULL, 'Feuerverzinken nach DIN EN ISO 1461', NULL, NULL, 1240, 'kg', 0.85),
        ('verzinken', 2, NULL, 'Pulverbeschichten RAL 7016', NULL, NULL, 46, 'm²', 14.20),
        ('hafen', 1, 'LB-30', 'Lochblech 3 mm, Rv 5-8', 'S235JR', NULL, 160, 'Stk', 46.50),
        ('hafen', 2, 'FL-4010', 'Flachstahl 40 x 10 mm', 'S235JR', NULL, 320, 'm', 4.85),
        ('hafen', 3, 'RR-4226', 'Rundrohr 42,4 x 2,6 mm', 'S235JRH', NULL, 240, 'm', 9.40),
        ('kleinteile', 1, 'SA-12110', 'Schwerlastanker M12 x 110, verzinkt', NULL, NULL, 80, 'Stk', 3.10),
        ('kleinteile', 2, 'SK-1030', 'Sechskantschraube M10 x 30, verzinkt', '8.8', NULL, 200, 'Stk', 0.42),
        ('kleinteile', 3, 'MU-10', 'Sechskantmutter M10, verzinkt', '8', NULL, 200, 'Stk', 0.19);
    INSERT INTO demo_we_ware (vorgang, nr, art, text, menge, einheit, preis) VALUES
        ('lindenhof', 5, 'NEBENKOSTEN', 'Zuschnitt und Anlieferung', 1, 'psch', 95.00),
        ('hafen', 4, 'NEBENKOSTEN', 'Zuschnitt und Anlieferung', 1, 'psch', 592.00),
        ('kleinteile', 4, 'NEBENKOSTEN', 'Fracht', 1, 'psch', 42.60);

    -- Belege: Auftragsbestätigung, Lieferscheine, Rechnung. tage = Arbeitstag vor so vielen Tagen, 0 = heute -------
    CREATE TEMP TABLE demo_we_beleg (nummer text, vorgang text, typ text, tage int, lieferant text, kommission text,
                                     projekt text) ON COMMIT DROP;
    INSERT INTO demo_we_beleg
    SELECT n.nummer, v.vorgang, n.typ, n.tage, v.lieferant, v.kommission, CASE WHEN n.typ = 'RECHNUNG' THEN v.projekt END
    FROM (VALUES
        ('passt', 'Stahlhandel Beispiel KG', 'Neubau Hafen Haus B', NULL),
        ('weniger', 'Schrauben Muster GmbH', 'Neubau Hafen Haus B', NULL),
        ('rohre', 'Stahlhandel Beispiel KG', 'Neubau Hafen Haus B', 'Neubau Wohnanlage Hafen, Haus B'),
        ('verbogen', 'Stahlhandel Beispiel KG', 'Neubau Hafen Haus B', 'Neubau Wohnanlage Hafen, Haus B'),
        ('anker', 'Schrauben Muster GmbH', 'Zaun Bauhof Musterdorf', 'Zaun Bauhof Musterdorf'),
        ('profile', 'Stahlhandel Beispiel KG', 'Neubau Hafen Haus B', 'Neubau Wohnanlage Hafen, Haus B'),
        ('stangen', 'Stahlhandel Beispiel KG', 'Neubau Hafen Haus B', 'Neubau Wohnanlage Hafen, Haus B')
    ) AS v(vorgang, lieferant, kommission, projekt)
    JOIN (VALUES
        ('passt', 'AUFTRAGSBESTAETIGUNG', 'SB-AB-24655', 7), ('passt', 'LIEFERSCHEIN', 'SB-LS-77930', 0),
        ('weniger', 'AUFTRAGSBESTAETIGUNG', 'SM-AB-795', 6), ('weniger', 'LIEFERSCHEIN', 'SM-LS-795', 0),
        ('rohre', 'AUFTRAGSBESTAETIGUNG', 'SB-AB-24630', 12), ('rohre', 'LIEFERSCHEIN', 'SB-LS-77901', 4),
        ('rohre', 'RECHNUNG', 'SB-24630', 3),
        ('verbogen', 'AUFTRAGSBESTAETIGUNG', 'SB-AB-24588', 24), ('verbogen', 'LIEFERSCHEIN', 'SB-LS-77866', 15),
        ('verbogen', 'RECHNUNG', 'SB-24588', 14),
        ('anker', 'AUFTRAGSBESTAETIGUNG', 'SM-AB-772', 13), ('anker', 'LIEFERSCHEIN', 'SM-LS-772', 8),
        ('anker', 'RECHNUNG', 'SM-772', 7),
        ('profile', 'AUFTRAGSBESTAETIGUNG', 'SB-AB-24540', 33), ('profile', 'LIEFERSCHEIN', 'SB-LS-77820', 26),
        ('profile', 'LIEFERSCHEIN', 'SB-LS-77852', 18), ('profile', 'RECHNUNG', 'SB-24540', 17),
        ('stangen', 'AUFTRAGSBESTAETIGUNG', 'SB-AB-24571', 28), ('stangen', 'LIEFERSCHEIN', 'SB-LS-77840', 21),
        ('stangen', 'RECHNUNG', 'SB-24571', 20)
    ) AS n(vorgang, typ, nummer, tage) ON n.vorgang = v.vorgang;

    -- Auf welchem Lieferschein was steht -----------------------------------------------------------------------------
    CREATE TEMP TABLE demo_we_geliefert (lieferschein text, nr int, menge numeric, charge text) ON COMMIT DROP;
    INSERT INTO demo_we_geliefert VALUES
        ('SB-LS-77930', 1, 12, 'CH-481207'), ('SB-LS-77930', 2, 8, 'CH-479930'),
        ('SM-LS-795', 1, 150, 'LOS-22817'), ('SM-LS-795', 2, 200, 'LOS-22790'), ('SM-LS-795', 3, 400, NULL),
        ('SB-LS-77901', 1, 10, 'CH-480716'), ('SB-LS-77901', 2, 6, 'CH-480122'),
        ('SB-LS-77866', 1, 15, 'CH-478855'), ('SB-LS-77866', 2, 4, 'CH-479012'),
        ('SM-LS-772', 1, 60, 'LOS-22745'), ('SM-LS-772', 2, 100, NULL),
        ('SB-LS-77820', 1, 5, 'CH-477301'), ('SB-LS-77852', 1, 3, 'CH-478440'),
        ('SB-LS-77840', 1, 12, 'CH-477968'), ('SB-LS-77840', 2, 5, 'CH-478102'),
        ('SB-LS-77812', 1, 96, 'CH-480122'), ('SB-LS-77812', 2, 72, 'CH-480533'), ('SB-LS-77812', 3, 18, 'CH-479488'),
        ('SB-LS-77812', 4, 24, 'CH-480014'),
        ('VZ-LS-8231', 1, 1240, NULL), ('VZ-LS-8231', 2, 46, NULL),
        ('SB-LS-77544', 1, 160, 'CH-474310'), ('SB-LS-77544', 2, 320, 'CH-474822'), ('SB-LS-77544', 3, 240, 'CH-475106'),
        ('SM-LS-781', 1, 80, 'LOS-22803'), ('SM-LS-781', 2, 200, 'LOS-22766'), ('SM-LS-781', 3, 200, 'LOS-22771');

    FOR b IN SELECT x.*, CASE WHEN x.tage = 0 THEN CURRENT_DATE ELSE pg_temp.demo_werktag(x.tage) END AS tag,
                    (SELECT sum(round(w.menge * w.preis, 2)) FROM demo_we_ware w WHERE w.vorgang = x.vorgang) AS netto,
                    (SELECT min(CASE WHEN l.tage = 0 THEN CURRENT_DATE ELSE pg_temp.demo_werktag(l.tage) END)
                     FROM demo_we_beleg l WHERE l.vorgang = x.vorgang AND l.typ = 'LIEFERSCHEIN') AS erste_lieferung
             FROM demo_we_beleg x ORDER BY x.tage DESC, x.nummer LOOP
        INSERT INTO lieferant_dokument (lieferant_id, typ, original_dateiname, gespeicherter_dateiname, upload_datum,
                                        ausgeblendet, version)
        SELECT l.id, b.typ, b.nummer || '.pdf', 'demo-lf-' || b.nummer || '.pdf',
               least(b.tag + time '07:20', LOCALTIMESTAMP(0)), false, 0
        FROM lieferanten l WHERE l.lieferantenname = b.lieferant
        RETURNING id INTO STRICT dok;
        INSERT INTO lieferant_geschaeftsdokument (id, dokument_nummer, dokument_datum, betrag_netto, betrag_brutto,
                                                  mwst_satz, zahlungsziel, liefertermin, bestellnummer, bezahlt,
                                                  bereits_gezahlt, genehmigt, lagerbestellung,
                                                  manuelle_pruefung_erforderlich, verifiziert, mit_skonto, datenquelle,
                                                  analysiert_am)
        VALUES (dok, b.nummer, b.tag, CASE WHEN b.typ <> 'LIEFERSCHEIN' THEN b.netto END,
                CASE WHEN b.typ <> 'LIEFERSCHEIN' THEN round(b.netto * 1.19, 2) END, 0.1900,
                CASE WHEN b.typ = 'RECHNUNG' THEN b.tag + 30 END,
                CASE WHEN b.typ = 'AUFTRAGSBESTAETIGUNG' THEN b.erste_lieferung END, b.kommission, false, false, true,
                false, false, true, false, 'MANUELL', least(b.tag + time '07:25', LOCALTIMESTAMP(0)));
        INSERT INTO lieferant_dokument_projekt_anteil (dokument_id, projekt_id, absoluter_betrag, berechneter_betrag,
                                                       streckung_jahre, beschreibung, zugeordnet_am)
        SELECT dok, p.id, b.netto, b.netto, 1,
               (SELECT string_agg(w.text, ', ' ORDER BY w.nr) FROM demo_we_ware w WHERE w.vorgang = b.vorgang),
               b.tag + time '10:00'
        FROM projekt p WHERE p.bauvorhaben = b.projekt;
    END LOOP;
    -- Verknüpfung: Lieferschein → Auftragsbestätigung, Rechnung → jeder ihrer Lieferscheine
    INSERT INTO lieferant_dokument_verknuepfung (dokument_id, verknuepft_id)
    SELECT pg_temp.demo_beleg_id(nach.nummer), pg_temp.demo_beleg_id(vor.nummer)
    FROM demo_we_beleg nach JOIN demo_we_beleg vor ON vor.vorgang = nach.vorgang
    WHERE (nach.typ, vor.typ) IN (('LIEFERSCHEIN', 'AUFTRAGSBESTAETIGUNG'), ('RECHNUNG', 'LIEFERSCHEIN'));

    -- Belege aus demo-einkauf.sql: nur noch die Positionen. Die Rechnungen dort bleiben ohne, sie zeigen das Zuordnen.
    INSERT INTO demo_we_beleg (vorgang, typ, nummer)
    VALUES ('lindenhof', 'AUFTRAGSBESTAETIGUNG', 'SB-AB-24518'), ('lindenhof', 'LIEFERSCHEIN', 'SB-LS-77812'),
           ('verzinken', 'LIEFERSCHEIN', 'VZ-LS-8231'),
           ('hafen', 'AUFTRAGSBESTAETIGUNG', 'SB-AB-24410'), ('hafen', 'LIEFERSCHEIN', 'SB-LS-77544'),
           ('kleinteile', 'AUFTRAGSBESTAETIGUNG', 'SM-AB-781'), ('kleinteile', 'LIEFERSCHEIN', 'SM-LS-781');
    PERFORM pg_temp.demo_beleg_position(pg_temp.demo_beleg_id(x.nummer), w.nr, w.art, w.artikelnummer, w.text,
                                        w.werkstoff, w.abmessung, NULL, w.menge, w.einheit, w.preis)
    FROM demo_we_beleg x JOIN demo_we_ware w ON w.vorgang = x.vorgang
    WHERE x.typ <> 'LIEFERSCHEIN' ORDER BY x.nummer, w.nr;
    PERFORM pg_temp.demo_beleg_position(pg_temp.demo_beleg_id(x.nummer), w.nr, w.art, w.artikelnummer, w.text,
                                        w.werkstoff, w.abmessung, g.charge, g.menge, w.einheit, NULL)
    FROM demo_we_beleg x JOIN demo_we_geliefert g ON g.lieferschein = x.nummer
    JOIN demo_we_ware w ON w.vorgang = x.vorgang AND w.nr = g.nr ORDER BY x.nummer, w.nr;

    -- Kontrollen am Handy, eine gute Stunde nach der Lieferung ---------------------------------------------------------
    INSERT INTO wareneingang_kontrolle (lieferschein_id, mitarbeiter_id, vorgang_id, kontrolliert_am, ergebnis)
    SELECT d.id, pg_temp.demo_ma(v.wer), gen_random_uuid()::text, d.upload_datum::date + v.uhr, 'PASST'
    FROM (VALUES ('SB-LS-77544', 'Lena', time '09:40'), ('SB-LS-77820', 'Jonas', time '08:35'),
                 ('SB-LS-77840', 'Lena', time '08:50'), ('SB-LS-77852', 'Jonas', time '08:30'),
                 ('SB-LS-77866', 'Paul', time '09:10'), ('SM-LS-772', 'Lena', time '08:45'),
                 ('SB-LS-77812', 'Jonas', time '09:55'), ('SB-LS-77901', 'Jonas', time '08:40'),
                 ('VZ-LS-8231', 'Lena', time '09:50'), ('SM-LS-781', 'Lena', time '10:05')) AS v(nummer, wer, uhr)
    JOIN lieferant_dokument d ON d.id = pg_temp.demo_beleg_id(v.nummer);
    -- schon_geliefert und hinweis so, wie das Programm sie an diesem Tag berechnet hat; angekommen = laut Lieferschein
    INSERT INTO wareneingang_position (kontrolle_id, position_nr, bezeichnung, artikelnummer, werkstoff, abmessung,
                                       charge, einheit, bestellt, bestellt_einheit, laut_lieferschein, schon_geliefert,
                                       angekommen, hinweis)
    SELECT wk.id, w.nr, w.text, w.artikelnummer, w.werkstoff, w.abmessung, g.charge, w.einheit,
           CASE WHEN ab.nummer IS NOT NULL THEN w.menge END, CASE WHEN ab.nummer IS NOT NULL THEN w.einheit END,
           g.menge, CASE WHEN x.nummer = 'SB-LS-77852' THEN 5 END, g.menge,
           CASE WHEN g.menge < w.menge AND x.nummer <> 'SB-LS-77852' THEN 'NOCH_OFFEN' END
    FROM wareneingang_kontrolle wk
    JOIN demo_we_beleg x ON pg_temp.demo_beleg_id(x.nummer) = wk.lieferschein_id
    JOIN demo_we_geliefert g ON g.lieferschein = x.nummer
    JOIN demo_we_ware w ON w.vorgang = x.vorgang AND w.nr = g.nr
    LEFT JOIN demo_we_beleg ab ON ab.vorgang = x.vorgang AND ab.typ = 'AUFTRAGSBESTAETIGUNG';

    -- Gemeldete Mängel mit Reklamation, immer an der ersten Position. Text wie MangelReklamation im Programm ---------
    FOR k IN SELECT v.*, wk.id AS kontrolle_id, wk.kontrolliert_am, wk.mitarbeiter_id, d.id AS lieferschein_id,
                    d.lieferant_id, p.id AS position_id, p.bezeichnung, p.artikelnummer, p.laut_lieferschein,
                    m.vorname || ' ' || m.nachname AS von
             FROM (VALUES
                 ('SB-LS-77840', 'MENGE_FALSCH', 'falsche Menge', 10, NULL, 'STORNIERT', ARRAY[]::text[]),
                 ('SB-LS-77866', 'BESCHAEDIGT', 'beschädigt', 15, 'Zwei Stäbe verbogen, vermutlich beim Abladen.',
                  'ABGESCHLOSSEN', ARRAY['wareneingang-flachstahl-verbogen.jpg', 'wareneingang-palette.jpg']),
                 ('SB-LS-77901', 'MENGE_FALSCH', 'falsche Menge', 8, 'Zwei Rohre fehlen, der Fahrer weiß Bescheid.',
                  'OFFEN', ARRAY['wareneingang-rohre.jpg'])
             ) AS v(nummer, mangel, mangel_text, angekommen, bemerkung, status, fotos)
             JOIN lieferant_dokument d ON d.id = pg_temp.demo_beleg_id(v.nummer)
             JOIN wareneingang_kontrolle wk ON wk.lieferschein_id = d.id
             JOIN wareneingang_position p ON p.kontrolle_id = wk.id AND p.position_nr = 1
             JOIN mitarbeiter m ON m.id = wk.mitarbeiter_id
             ORDER BY wk.kontrolliert_am LOOP
        INSERT INTO lieferant_reklamation (lieferant_id, lieferschein_id, wareneingang_kontrolle_id, erstellt_von_id,
                                           erstellt_am, status, version, beschreibung)
        VALUES (k.lieferant_id, k.lieferschein_id, k.kontrolle_id, k.mitarbeiter_id, k.kontrolliert_am, k.status, 0,
                format(E'Mängel bei der Wareneingangskontrolle am %s, Lieferschein %s:\n- %s (Artikelnummer %s): %s. '
                       'Laut Lieferschein %s Stk, angekommen %s Stk.%s', to_char(k.kontrolliert_am, 'DD.MM.YYYY'),
                       k.nummer, k.bezeichnung, k.artikelnummer, k.mangel_text, trim_scale(k.laut_lieferschein),
                       k.angekommen, coalesce(' ' || k.bemerkung, '')))
        RETURNING id INTO reklamation;
        UPDATE wareneingang_kontrolle SET ergebnis = 'MANGEL', reklamation_id = reklamation WHERE id = k.kontrolle_id;
        UPDATE wareneingang_position SET eingabe_index = 0, angekommen = k.angekommen, mangel = k.mangel,
                                         bemerkung = k.bemerkung, reklamation_id = reklamation
        WHERE id = k.position_id;
        FOR foto IN SELECT f.name, k.kontrolliert_am + f.nr * interval '1 minute' AS am
                    FROM unnest(k.fotos) WITH ORDINALITY AS f(name, nr) ORDER BY f.nr LOOP
            INSERT INTO lieferant_bild (lieferant_id, reklamation_id, original_dateiname, gespeicherter_dateiname,
                                        erstellt_am, mitarbeiter_id)
            VALUES (k.lieferant_id, reklamation, 'foto.jpg', foto.name, foto.am, k.mitarbeiter_id)
            RETURNING id INTO bild;
            INSERT INTO wareneingang_foto (kontrolle_id, position_id, foto_id, bild_id)
            VALUES (k.kontrolle_id, k.position_id, gen_random_uuid()::text, bild);
            INSERT INTO wareneingang_verlauf (kontrolle_id, am, mitarbeiter_id, von_name, art, text)
            VALUES (k.kontrolle_id, foto.am, k.mitarbeiter_id, k.von, 'FOTO',
                    'Foto zu ' || k.bezeichnung || ' hinzugefügt.');
        END LOOP;
    END LOOP;

    -- Erika klärt die verbogenen Flachstähle …
    SELECT id, reklamation_id INTO STRICT kontrolle, reklamation
    FROM wareneingang_kontrolle WHERE lieferschein_id = pg_temp.demo_beleg_id('SB-LS-77866');
    UPDATE wareneingang_kontrolle SET klaerung_ergebnis = 'GUTSCHRIFT', klaerung_am = pg_temp.demo_werktag(12) + time '14:15',
           klaerung_von_id = pg_temp.demo_ma('Erika'), klaerung_bemerkung = 'Lieferant schreibt 52,00 € gut.', version = 1
    WHERE id = kontrolle;
    INSERT INTO wareneingang_verlauf (kontrolle_id, am, mitarbeiter_id, von_name, art, text)
    VALUES (kontrolle, pg_temp.demo_werktag(12) + time '14:15', pg_temp.demo_ma('Erika'), 'Erika Musterfrau', 'GEKLAERT',
            'Mangel geklärt (Reklamation Nr. ' || reklamation
            || '): Gutschrift vom Lieferanten. Lieferant schreibt 52,00 € gut.');

    -- … und berichtigt die Stangen: Sie waren doch vollzählig
    SELECT id, reklamation_id INTO STRICT kontrolle, reklamation
    FROM wareneingang_kontrolle WHERE lieferschein_id = pg_temp.demo_beleg_id('SB-LS-77840');
    UPDATE wareneingang_kontrolle SET ergebnis = 'PASST', version = 1 WHERE id = kontrolle;
    UPDATE wareneingang_position SET angekommen = 12, mangel = NULL, reklamation_id = NULL
    WHERE kontrolle_id = kontrolle AND position_nr = 1;
    INSERT INTO wareneingang_verlauf (kontrolle_id, am, mitarbeiter_id, von_name, art, text)
    SELECT kontrolle, pg_temp.demo_werktag(19) + time '14:20', pg_temp.demo_ma('Erika'), 'Erika Musterfrau', t.art, t.text
    FROM (VALUES (1, 'BERICHTIGT', 'Rundstahl 16 mm: angekommen 10 → 12 Stk, Mangel falsche Menge → keiner. '
                     || 'Grund: Zwei Stangen lagen schon an der Säge.'),
                 (2, 'REKLAMATION', 'Reklamation Nr. ' || reklamation
                     || ' storniert, es ist kein offener Mangel mehr übrig.')) AS t(nr, art, text) ORDER BY t.nr;

    RAISE NOTICE 'Wareneingang geladen: 8 Lieferungen in 7 Vorgängen, dazu Positionen für % Belege.',
        (SELECT count(*) FROM demo_we_beleg);
END $$;
