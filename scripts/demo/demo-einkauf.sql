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

    RAISE NOTICE 'Einkauf geladen: 6 Lieferantenrechnungen (2 offen zum Zuordnen), Ansprechpartner, Notizen, E-Mails.';
END $$;
