-- Demo: Einkauf und Lieferanten (Teil nach demo-laufend.sql, nur wenn Teil 1 in derselben
-- psql-Sitzung geladen hat). Jeder Lieferant hat Rechnungen, einen Ansprechpartner,
-- eine Notiz und eine E-Mail.
--
-- Lieferantenrechnungen:
--   SB-24518 Stahlhandel, VZ-8231 Verzinkerei   noch keinem Projekt zugeordnet: In der Vorführung
--                                              unter Einkauf → Bestellungen → "Rechnung zuordnen"
--                                              der Balkonanlage Lindenhof zuordnen. PDFs aus
--                                              scripts/demo/belege/ (kopiert demo-starten.sh).
--   SB-24410, VZ-8190, SM-760, GE-5521          schon zugeordnet und bezahlt (Neubau Hafen bzw.
--                                              Vordach Beispiel), PDFs aus demo-pdfs.sql.
-- Bestellvorgänge (Angebot → Auftragsbestätigung → Lieferschein → Rechnung, verknüpft):
--   Lindenhof (Stahlhandel, Verzinkerei)        komplette Kette zu den beiden offenen Rechnungen
--   Neubau Hafen (Stahlhandel)                  komplette Kette bis zur bezahlten Rechnung SB-24410
--   Zaun Bauhof, Glas für Neubau Hafen          bestellt, mit Liefertermin in 4 bzw. 18 Tagen
--   Schrauben für Lindenhof                     geliefert, Rechnung fehlt noch
--   Geländer Familie Muster, Verzinkung Zaun    Angebote, noch nicht bestellt
-- Zugeordnete Rechnungen zählen über ihren Projekt-Anteil zu den Materialkosten des
-- Projekts; deshalb stehen sie nicht zusätzlich in materialkosten.

DO $$
DECLARE
    e record;
    dok bigint;
BEGIN
    IF current_setting('demo.geladen', true) IS DISTINCT FROM 'ja' THEN
        RAISE NOTICE 'Teil 1 der Demo-Daten wurde nicht geladen, Einkauf wird nicht angelegt.';
        RETURN;
    END IF;

    FOR e IN SELECT * FROM (VALUES
        ('Stahlhandel Beispiel KG', 'SB-24518', 'demo-rechnung-stahlhandel-SB-24518.pdf', 4, 2585.60, 30, NULL, NULL),
        ('Verzinkerei Probe', 'VZ-8231', 'demo-rechnung-verzinkerei-VZ-8231.pdf', 2, 1827.20, 14, NULL, NULL),
        ('Stahlhandel Beispiel KG', 'SB-24410', 'demo-lf-SB-24410.pdf', 56, 11840.00, 30,
         'Neubau Wohnanlage Hafen, Haus B', 'Lochbleche, Flachstahl und Rohre'),
        ('Verzinkerei Probe', 'VZ-8190', 'demo-lf-VZ-8190.pdf', 38, 6920.00, 14,
         'Neubau Wohnanlage Hafen, Haus B', 'Feuerverzinken und Pulverbeschichten RAL 7016'),
        ('Schrauben Muster GmbH', 'SM-760', 'demo-lf-SM-760.pdf', 50, 380.40, 14,
         'Neubau Wohnanlage Hafen, Haus B', 'Schwerlastanker M12 und Befestigungsmaterial'),
        ('Glas Exempel GmbH', 'GE-5521', 'demo-lf-GE-5521.pdf', 20, 465.80, 30,
         'Vordach Beispiel', 'VSG 2 x 8 mm, 2000 x 1200, Kanten poliert')
    ) AS t(lieferant, nummer, datei, vor_tagen, netto, ziel_tage, projekt, inhalt) LOOP
        INSERT INTO lieferant_dokument (lieferant_id, typ, original_dateiname, gespeicherter_dateiname, upload_datum,
                                        ausgeblendet, version)
        SELECT l.id, 'RECHNUNG', 'Rechnung ' || e.nummer || '.pdf', e.datei, (CURRENT_DATE - e.vor_tagen) + time '09:15',
               false, 0
        FROM lieferanten l WHERE l.lieferantenname = e.lieferant
        RETURNING id INTO dok;
        INSERT INTO lieferant_geschaeftsdokument (id, dokument_nummer, dokument_datum, betrag_netto, betrag_brutto,
                                                  mwst_satz, zahlungsziel, bezahlt, bereits_gezahlt, genehmigt,
                                                  lagerbestellung, manuelle_pruefung_erforderlich, verifiziert,
                                                  mit_skonto, datenquelle, analysiert_am)
        VALUES (dok, e.nummer, CURRENT_DATE - e.vor_tagen, e.netto, round(e.netto * 1.19, 2), 0.1900,
                CURRENT_DATE - e.vor_tagen + e.ziel_tage, e.projekt IS NOT NULL, e.projekt IS NOT NULL, true,
                false, false, true, false, 'MANUELL', (CURRENT_DATE - e.vor_tagen) + time '09:20');
        -- Zugeordnet wie über "Rechnung zuordnen" (Betrag netto, Anteil 100 %)
        INSERT INTO lieferant_dokument_projekt_anteil (dokument_id, projekt_id, absoluter_betrag, berechneter_betrag,
                                                       streckung_jahre, beschreibung, zugeordnet_am)
        SELECT dok, p.id, e.netto, e.netto, 1, e.inhalt, (CURRENT_DATE - e.vor_tagen + 1) + time '10:00'
        FROM projekt p WHERE p.bauvorhaben = e.projekt;
    END LOOP;

    -- Bestellvorgänge: Angebot → Auftragsbestätigung (mit Liefertermin) → Lieferschein → Rechnung,
    -- untereinander verknüpft wie über "Dokument zur Kette hinzufügen". Die Bestellübersicht
    -- (Einkauf → Bestellungen) zeigt sie je nach Stand unter Angebote, Bestellt, Rechnung zuordnen
    -- bzw. Erledigt. PDFs erzeugt demo-pdfs.sql (Dateiname "demo-lf-…").
    CREATE TEMP TABLE demo_ek (schluessel text PRIMARY KEY, id bigint) ON COMMIT DROP;
    INSERT INTO demo_ek
    SELECT ld.gespeicherter_dateiname, ld.id FROM lieferant_dokument ld
    WHERE ld.gespeicherter_dateiname IN ('demo-rechnung-stahlhandel-SB-24518.pdf', 'demo-rechnung-verzinkerei-VZ-8231.pdf',
                                         'demo-lf-SB-24410.pdf');
    FOR e IN SELECT * FROM (VALUES
        -- Balkonanlage Lindenhof: komplette Kette bis zur Rechnung, die noch zugeordnet werden muss
        ('Stahlhandel Beispiel KG', 'ANGEBOT', 'SB-A-3311', 24, 2585.60, NULL::int, 'Lindenhof'),
        ('Stahlhandel Beispiel KG', 'AUFTRAGSBESTAETIGUNG', 'SB-AB-24518', 9, 2585.60, -5, 'Lindenhof'),
        ('Stahlhandel Beispiel KG', 'LIEFERSCHEIN', 'SB-LS-77812', 5, 2585.60, NULL, 'Lindenhof'),
        ('Verzinkerei Probe', 'ANGEBOT', 'VZ-A-1290', 12, 1827.20, NULL, 'Lindenhof'),
        ('Verzinkerei Probe', 'LIEFERSCHEIN', 'VZ-LS-8231', 3, 1827.20, NULL, 'Lindenhof'),
        -- Neubau Hafen: erledigt, von der Anfrage bis zur bezahlten Rechnung
        ('Stahlhandel Beispiel KG', 'ANGEBOT', 'SB-A-3170', 70, 11840.00, NULL, 'Neubau Hafen Haus B'),
        ('Stahlhandel Beispiel KG', 'AUFTRAGSBESTAETIGUNG', 'SB-AB-24410', 62, 11840.00, -58, 'Neubau Hafen Haus B'),
        ('Stahlhandel Beispiel KG', 'LIEFERSCHEIN', 'SB-LS-77544', 57, 11840.00, NULL, 'Neubau Hafen Haus B'),
        -- Bestellt, Ware kommt noch (Liefertermin in Tagen ab heute)
        ('Stahlhandel Beispiel KG', 'AUFTRAGSBESTAETIGUNG', 'SB-AB-24602', 6, 3412.80, 4, 'Zaun Bauhof Musterdorf'),
        ('Glas Exempel GmbH', 'ANGEBOT', 'GE-A-5610', 5, 1184.00, NULL, 'Neubau Hafen Haus B'),
        ('Glas Exempel GmbH', 'AUFTRAGSBESTAETIGUNG', 'GE-AB-5610', 3, 1184.00, 18, 'Neubau Hafen Haus B'),
        -- Geliefert, die Rechnung fehlt noch
        ('Schrauben Muster GmbH', 'AUFTRAGSBESTAETIGUNG', 'SM-AB-781', 4, 412.60, -1, 'Lindenhof'),
        ('Schrauben Muster GmbH', 'LIEFERSCHEIN', 'SM-LS-781', 1, 412.60, NULL, 'Lindenhof'),
        -- Angebote, noch nicht bestellt
        ('Stahlhandel Beispiel KG', 'ANGEBOT', 'SB-A-3390', 2, 1968.40, NULL, 'Geländer Familie Muster'),
        ('Verzinkerei Probe', 'ANGEBOT', 'VZ-A-1302', 1, 2240.00, NULL, 'Zaun Bauhof Musterdorf')
    ) AS t(lieferant, typ, nummer, vor_tagen, netto, liefertermin, kommission) LOOP
        INSERT INTO lieferant_dokument (lieferant_id, typ, original_dateiname, gespeicherter_dateiname, upload_datum,
                                        ausgeblendet, version)
        SELECT l.id, e.typ, e.nummer || '.pdf', 'demo-lf-' || e.nummer || '.pdf', (CURRENT_DATE - e.vor_tagen) + time '08:40',
               false, 0
        FROM lieferanten l WHERE l.lieferantenname = e.lieferant
        RETURNING id INTO dok;
        INSERT INTO lieferant_geschaeftsdokument (id, dokument_nummer, dokument_datum, betrag_netto, betrag_brutto,
                                                  mwst_satz, liefertermin, bestellnummer, bezahlt, bereits_gezahlt,
                                                  genehmigt, lagerbestellung, manuelle_pruefung_erforderlich, verifiziert,
                                                  mit_skonto, datenquelle, analysiert_am)
        VALUES (dok, e.nummer, CURRENT_DATE - e.vor_tagen,
                CASE WHEN e.typ <> 'LIEFERSCHEIN' THEN e.netto END,
                CASE WHEN e.typ <> 'LIEFERSCHEIN' THEN round(e.netto * 1.19, 2) END, 0.1900,
                CURRENT_DATE + e.liefertermin, e.kommission, false, false, true, false, false, true, false, 'MANUELL',
                (CURRENT_DATE - e.vor_tagen) + time '08:45');
        INSERT INTO demo_ek VALUES (e.nummer, dok);
    END LOOP;
    -- Verknüpfung: dokument_id = Folgedokument, verknuepft_id = Vorgänger
    INSERT INTO lieferant_dokument_verknuepfung (dokument_id, verknuepft_id)
    SELECT nach.id, vor.id
    FROM (VALUES ('SB-AB-24518', 'SB-A-3311'), ('SB-LS-77812', 'SB-AB-24518'),
                 ('demo-rechnung-stahlhandel-SB-24518.pdf', 'SB-LS-77812'),
                 ('VZ-LS-8231', 'VZ-A-1290'), ('demo-rechnung-verzinkerei-VZ-8231.pdf', 'VZ-LS-8231'),
                 ('SB-AB-24410', 'SB-A-3170'), ('SB-LS-77544', 'SB-AB-24410'), ('demo-lf-SB-24410.pdf', 'SB-LS-77544'),
                 ('GE-AB-5610', 'GE-A-5610'), ('SM-LS-781', 'SM-AB-781')) AS v(nach, vor)
    JOIN demo_ek nach ON nach.schluessel = v.nach
    JOIN demo_ek vor ON vor.schluessel = v.vor;

    INSERT INTO lieferant_ansprechpartner (lieferant_id, anrede, vorname, nachname, aufgabe, telefon, email)
    SELECT l.id, a.anrede, a.vorname, a.nachname, a.aufgabe, a.telefon, a.email
    FROM (VALUES ('Stahlhandel Beispiel KG', 'HERR', 'Tim', 'Beispiel', 'Verkauf Innendienst', '01234 1111-12', 'stahlhandel@example.com'),
                 ('Verzinkerei Probe', 'FRAU', 'Sabine', 'Probe', 'Auftragsannahme', '01234 3333-20', 'verzinkerei@example.com'),
                 ('Schrauben Muster GmbH', 'HERR', 'Uwe', 'Muster', 'Außendienst', '01234 2222-30', 'schrauben@example.com'),
                 ('Glas Exempel GmbH', 'FRAU', 'Julia', 'Exempel', 'Verkauf', '01234 4444-15', 'glas@example.com'))
         AS a(lieferant, anrede, vorname, nachname, aufgabe, telefon, email)
    JOIN lieferanten l ON l.lieferantenname = a.lieferant;

    INSERT INTO lieferant_notiz (lieferant_id, text, erstellt_am)
    SELECT l.id, n.text, now() - (n.tage || ' days')::interval
    FROM (VALUES ('Stahlhandel Beispiel KG', 'Bestellungen bis 12 Uhr werden am nächsten Tag geliefert.', 90),
                 ('Verzinkerei Probe', 'Abholung freitags nur bis 13 Uhr. Gestelle zurückgeben.', 60),
                 ('Schrauben Muster GmbH', 'Ab 250 € netto versandkostenfrei.', 150),
                 ('Glas Exempel GmbH', 'VSG-Scheiben haben etwa vier Wochen Lieferzeit.', 45)) AS n(lieferant, text, tage)
    JOIN lieferanten l ON l.lieferantenname = n.lieferant;

    -- Reklamation bei der Verzinkerei (Reiter "Reklamationen"), schon erledigt
    INSERT INTO lieferant_reklamation (lieferant_id, erstellt_am, erstellt_von_id, beschreibung, status, version)
    SELECT l.id, (CURRENT_DATE - 33) + time '14:00', pg_temp.demo_ma('Lena'),
           'Zinkablauf an zwei Pfosten (Neubau Hafen), Nacharbeit kostenlos zugesagt und erledigt.', 'ABGESCHLOSSEN', 0
    FROM lieferanten l WHERE l.lieferantenname = 'Verzinkerei Probe';

    -- Je eine E-Mail im Verlauf des Lieferanten
    PERFORM pg_temp.demo_mail('IN', m.von, 'buero@mustermann-metallbau.test', m.betreff, m.text,
                              (CURRENT_DATE - m.tage) + time '13:25', NULL, NULL, l.id)
    FROM (VALUES ('Stahlhandel Beispiel KG', 'stahlhandel@example.com', 'Auftragsbestätigung Bestellung Lindenhof',
                  E'Guten Tag,\n\nwir bestätigen Ihre Bestellung für die Kommission Lindenhof. Lieferung frei Werkstatt.\n\nMit freundlichen Grüßen\nStahlhandel Beispiel KG', 9),
                 ('Verzinkerei Probe', 'verzinkerei@example.com', 'Abholbereit: Kommission Lindenhof',
                  E'Guten Tag,\n\nIhre Teile für Lindenhof sind verzinkt und pulverbeschichtet und können abgeholt werden.\n\nViele Grüße\nVerzinkerei Probe', 3),
                 ('Schrauben Muster GmbH', 'schrauben@example.com', 'Versandbestätigung Auftrag 760',
                  E'Guten Tag,\n\nIhre Bestellung wurde heute verschickt und ist morgen bei Ihnen.\n\nViele Grüße\nSchrauben Muster GmbH', 51),
                 ('Glas Exempel GmbH', 'glas@example.com', 'Liefertermin VSG Vordach',
                  E'Guten Tag,\n\ndie Scheibe für das Vordach ist in der Produktion. Liefertermin in zwei Wochen.\n\nViele Grüße\nGlas Exempel GmbH', 12))
         AS m(lieferant, von, betreff, text, tage)
    JOIN lieferanten l ON l.lieferantenname = m.lieferant;

    RAISE NOTICE 'Einkauf geladen: 6 Lieferantenrechnungen (2 offen zum Zuordnen), 15 Bestelldokumente in 7 Vorgängen, Ansprechpartner, Notizen, E-Mails.';
END $$;
