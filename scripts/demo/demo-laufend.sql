-- Demo: laufende Projekte (Teil nach demo-daten.sql, nur wenn Teil 1 in derselben
-- psql-Sitzung geladen hat). Jedes Projekt hat Leben in allen Reitern:
--
--   Neubau Wohnanlage Hafen, Haus B   Angebot → AB → 3 Abschlagsrechnungen (2 bezahlt, 1 offen)
--   Balkonanlage Lindenhof            Angebot → AB → Abschlagsrechnung; Bautagebuch mit den
--                                     5 Fotos aus scripts/demo/bilder/ (demo-starten.sh kopiert
--                                     sie als demo-bautagebuch-0N.jpg in die Upload-Ablage)
--   Zaun Bauhof Musterdorf            Angebot → AB → Abschlagsrechnung
--   Vordach Beispiel                  Angebot → AB, Montage steht noch aus
--   Balkongeländer und Vordach        nur ein Angebots-Entwurf: In der Vorführung wird daraus
--   Familie Muster                    live die Auftragsbestätigung ("Folgedokument erstellen").
--                                     Noch ohne Zeiten und Material, weil noch nicht beauftragt.
--
-- Dazu je Projekt Bautagebuch, ein Werkplan bzw. Aufmaßblatt als Datei (PDF aus
-- demo-pdfs.sql) und zwei E-Mails. Zeiten bucht demo-zeiten-auffuellen.sql auf alle
-- laufenden Projekte mit Produktkategorie. Zugeordnete Lieferantenrechnungen kommen aus
-- demo-einkauf.sql, Termine aus demo-termine.sql.

CREATE OR REPLACE FUNCTION pg_temp.demo_projekt_notiz(p_projekt bigint, p_wer text, p_vor_tagen int, p_text text)
RETURNS bigint AS $f$
    INSERT INTO projekt_notiz (projekt_id, mitarbeiter_id, notiz, erstellt_am, mobile_sichtbar, nur_fuer_ersteller)
    VALUES (p_projekt, pg_temp.demo_ma(p_wer), p_text, (CURRENT_DATE - p_vor_tagen) + time '15:30', true, false)
    RETURNING id;
$f$ LANGUAGE sql;

-- Werkplan oder Aufmaßblatt im Reiter "Dateien" (Gruppe Planungsdokumente)
CREATE OR REPLACE FUNCTION pg_temp.demo_projekt_plan(p_projekt bigint, p_titel text, p_vor_tagen int)
RETURNS void AS $f$
    INSERT INTO projekt_dokument (projekt, dokument_gruppe, original_dateiname, gespeicherter_dateiname, dateityp,
                                  upload_datum, uploaded_by_id)
    VALUES (p_projekt, 'PLANUNGSDOKUMENTE', p_titel || '.pdf', 'demo-plan-projekt-' || p_projekt || '.pdf',
            'application/pdf', CURRENT_DATE - p_vor_tagen, pg_temp.demo_ma('Max'));
$f$ LANGUAGE sql;

CREATE OR REPLACE FUNCTION pg_temp.demo_projekt(p_bauvorhaben text, p_kunde text, p_vor_tagen int, p_beschreibung text,
                                                p_kategorie text, p_menge numeric)
RETURNS bigint AS $f$
DECLARE
    p bigint;
BEGIN
    INSERT INTO projekt (auftragsnummer, bauvorhaben, kurzbeschreibung, kunden_id, strasse, plz, ort, projekt_art,
                         brutto_preis, anlegedatum, abgeschlossen, bezahlt, version)
    SELECT pg_temp.demo_auftragsnummer(CURRENT_DATE - p_vor_tagen), p_bauvorhaben, p_beschreibung, k.id,
           k.strasse, k.plz, k.ort, 'PAUSCHAL', 0, CURRENT_DATE - p_vor_tagen, false, false, 0
    FROM kunde k WHERE k.kundennummer = p_kunde
    RETURNING id INTO p;
    IF p_kategorie IS NOT NULL THEN
        INSERT INTO projekt_produktkategorie (projekt_id, produktkategorie_id, menge)
        SELECT p, id, p_menge FROM produktkategorie WHERE bezeichnung = p_kategorie;
    END IF;
    RETURN p;
END
$f$ LANGUAGE plpgsql;

DO $$
DECLARE
    buero CONSTANT text := 'buero@mustermann-metallbau.test';
    p bigint; kd bigint; ag bigint; ab bigint; mail bigint; notiz bigint;
    e record;
BEGIN
    IF current_setting('demo.geladen', true) IS DISTINCT FROM 'ja' THEN
        RAISE NOTICE 'Teil 1 der Demo-Daten wurde nicht geladen, laufende Projekte werden nicht angelegt.';
        RETURN;
    END IF;

    -- Neubau Wohnanlage Hafen, Haus B ------------------------------------------
    -- Großes Projekt, auf das die Werkstatt vormittags bucht (demo-zeiten-auffuellen.sql
    -- findet es über das Bauvorhaben).
    p := pg_temp.demo_projekt('Neubau Wohnanlage Hafen, Haus B', '1002', 60,
        '160 m Balkongeländer mit Lochblech und zwei Außentreppen für Haus B. Montage in zwei Bauabschnitten, '
        || 'Baubesprechung jeden Montag um 7:30 Uhr im Baucontainer.', 'Balkongeländer', 160);
    SELECT kunden_id INTO kd FROM projekt WHERE id = p;
    ag := pg_temp.demo_dokument('ANGEBOT', CURRENT_DATE - 66, p, NULL, kd, NULL, 'Neubau Wohnanlage Hafen, Haus B',
        '[{"t":"Balkongeländer mit Lochblechfüllung","b":"Feuerverzinkt und pulverbeschichtet RAL 7016, Pfosten seitlich an der Balkonplatte.","m":160,"e":"lfm","p":340},
          {"t":"Außentreppe, 12 Stufen, Gitterroststufen","b":"Wangen U-Profil, inklusive Podest und Geländer.","m":2,"e":"Stk","p":6850},
          {"t":"Montage vor Ort","b":"Zwei Monteure mit Hubsteiger.","m":120,"e":"h","p":65}]');
    ab := pg_temp.demo_dokument('AUFTRAGSBESTAETIGUNG', CURRENT_DATE - 60, p, NULL, kd, ag, 'Neubau Wohnanlage Hafen, Haus B',
        '[{"t":"Balkongeländer mit Lochblechfüllung","b":"Feuerverzinkt und pulverbeschichtet RAL 7016, Pfosten seitlich an der Balkonplatte.","m":160,"e":"lfm","p":340},
          {"t":"Außentreppe, 12 Stufen, Gitterroststufen","b":"Wangen U-Profil, inklusive Podest und Geländer.","m":2,"e":"Stk","p":6850},
          {"t":"Montage vor Ort","b":"Zwei Monteure mit Hubsteiger.","m":120,"e":"h","p":65}]');
    FOR e IN SELECT * FROM (VALUES (1, 35, 25000, true, 'Material bestellt, Fertigung Haus B begonnen.'),
                                   (2, 12, 20000, true, 'Erster Bauabschnitt montiert.'),
                                   (3, 2, 10000, false, 'Außentreppen gefertigt und verzinkt.')) AS t(nr, vor_tagen, betrag, bezahlt, text) LOOP
        PERFORM pg_temp.demo_dokument('ABSCHLAGSRECHNUNG', CURRENT_DATE - e.vor_tagen, p, NULL, kd, ab,
            e.nr || '. Abschlag Neubau Wohnanlage Hafen, Haus B',
            jsonb_build_array(jsonb_build_object('t', e.nr || '. Abschlag laut Auftragsbestätigung', 'b', e.text,
                                                 'm', 1, 'e', 'psch', 'p', e.betrag)),
            p_bezahlt => e.bezahlt, p_abschlag => e.nr);
    END LOOP;
    INSERT INTO materialkosten (projekt_id, lieferant_id, beschreibung, betrag, rechnungsnummer)
    VALUES (p, NULL, 'Hubsteiger-Miete, 3 Tage', 640.00, 'Mietpark 2291');
    PERFORM pg_temp.demo_projekt_notiz(p, 'Max', 58, 'Auftrag erteilt. Baubesprechung jeden Montag um 7:30 Uhr im Baucontainer.');
    PERFORM pg_temp.demo_projekt_notiz(p, 'Jonas', 40, 'Erste sechs Balkone in Haus B montiert, alle Anker gesetzt und protokolliert.');
    PERFORM pg_temp.demo_projekt_notiz(p, 'Lena', 10, 'Lochbleche der zweiten Lieferung geprüft: zwei Bleche mit Kratzern, gehen zurück.');
    PERFORM pg_temp.demo_projekt_plan(p, 'Werkplan Balkongeländer Haus B', 58);
    mail := pg_temp.demo_mail('IN', 'kunde2@example.com', buero, 'Terminplan Außentreppen Haus B',
        E'Guten Tag Herr Mustermann,\n\nanbei die Bitte um einen Termin für die beiden Außentreppen. Der Estrich ist ab nächster Woche fertig.\n\nViele Grüße\nWohnbau Exempel GmbH, Bauleitung',
        (CURRENT_DATE - 20) + time '10:12', p, NULL, NULL);
    PERFORM pg_temp.demo_mail('OUT', buero, 'kunde2@example.com', 'AW: Terminplan Außentreppen Haus B',
        E'Guten Tag Herr Probe,\n\ndie Außentreppen setzen wir in der übernächsten Woche, Dienstag und Mittwoch. Bitte die Zufahrt für den Kran freihalten.\n\nViele Grüße\nMax Mustermann',
        (CURRENT_DATE - 19) + time '08:05', p, NULL, NULL, mail);

    -- Balkonanlage Lindenhof ---------------------------------------------------
    -- Stahl und Verzinkung fehlen bewusst: Die beiden offenen Lieferantenrechnungen
    -- (demo-einkauf.sql) werden in der Vorführung diesem Projekt zugeordnet.
    p := pg_temp.demo_projekt('Balkonanlage Lindenhof', '1002', 49,
        'Holzbalkone zurückbauen, 6 Stahlbalkone mit Alu-Füllung und eine Montagetreppe mit Podest. '
        || 'Bauleitung vor Ort: Herr Probe.', 'Balkongeländer', 36);
    SELECT kunden_id INTO kd FROM projekt WHERE id = p;
    ag := pg_temp.demo_dokument('ANGEBOT', CURRENT_DATE - 52, p, NULL, kd, NULL, 'Balkonanlage Lindenhof',
        '[{"t":"Rückbau Holzbalkone","b":"Abbruch und Entsorgung der alten Holzbalkone.","m":6,"e":"Stk","p":380},
          {"t":"Stahlbalkon mit Alu-Füllung","b":"Konsolen feuerverzinkt, Geländer mit Alu-Füllung.","m":36,"e":"lfm","p":520},
          {"t":"Montagetreppe mit Podest","b":"Feuerverzinkt, Gitterroststufen.","m":1,"e":"Stk","p":4650}]');
    ab := pg_temp.demo_dokument('AUFTRAGSBESTAETIGUNG', CURRENT_DATE - 49, p, NULL, kd, ag, 'Balkonanlage Lindenhof',
        '[{"t":"Rückbau Holzbalkone","b":"Abbruch und Entsorgung der alten Holzbalkone.","m":6,"e":"Stk","p":380},
          {"t":"Stahlbalkon mit Alu-Füllung","b":"Konsolen feuerverzinkt, Geländer mit Alu-Füllung.","m":36,"e":"lfm","p":520},
          {"t":"Montagetreppe mit Podest","b":"Feuerverzinkt, Gitterroststufen.","m":1,"e":"Stk","p":4650}]');
    PERFORM pg_temp.demo_dokument('ABSCHLAGSRECHNUNG', CURRENT_DATE - 20, p, NULL, kd, ab, '1. Abschlag Balkonanlage Lindenhof',
        '[{"t":"1. Abschlag laut Auftragsbestätigung","b":"Rückbau erledigt, Konsolen gesetzt.","m":1,"e":"psch","p":10000}]',
        p_bezahlt => true, p_abschlag => 1);
    INSERT INTO materialkosten (projekt_id, lieferant_id, beschreibung, betrag, rechnungsnummer)
    SELECT p, id, 'Schwerlastanker und Befestigungsmaterial', 214.60, 'SM-781' FROM lieferanten
    WHERE lieferantenname = 'Schrauben Muster GmbH';
    FOR e IN SELECT * FROM (VALUES
        (1, 46, 'Max', 'Aufmaß vor Ort: alter Holzbalkon ist morsch und wird komplett zurückgebaut. Maße eingetragen, neue Balkontiefe 1,60 m.', '01-aufmass-bestand.jpg'),
        (2, 45, 'Max', 'Zugang und Podest aufgemessen. Höhe bis Oberkante Fertigfußboden notiert, die Treppe kommt seitlich an.', '02-aufmass-zugang.jpg'),
        (3, 44, 'Max', 'Bestandsgeländer an der Treppe wird mit ersetzt. Paletten vom Bauherrn stehen noch im Weg, Bauleiter ist informiert.', '03-bestand-gelaender.jpg'),
        (4, 26, 'Jonas', 'Rohbau fertig, Gerüst steht. Deckenaufmaß für die Konsolen genommen, Anker passen.', '04-rohbau-geruest.jpg'),
        (5, 12, 'Jonas', 'Montagetreppe gesetzt und Podest verschraubt. Geländer an der Treppe folgt nächste Woche.', '05-treppe-bauzustand.jpg'),
        (6, 3, 'Max', 'Alle Balkone montiert, Alu-Füllungen eingesetzt. Abnahme mit dem Bauleiter am Freitag.', NULL)
    ) AS t(nr, vor_tagen, wer, text, original) LOOP
        notiz := pg_temp.demo_projekt_notiz(p, e.wer, e.vor_tagen, e.text);
        CONTINUE WHEN e.original IS NULL;
        INSERT INTO projekt_notiz_bild (notiz_id, gespeicherter_dateiname, original_dateiname, dateityp, erstellt_am)
        VALUES (notiz, 'demo-bautagebuch-0' || e.nr || '.jpg', e.original, 'image/jpeg',
                (CURRENT_DATE - e.vor_tagen) + time '15:30');
    END LOOP;
    PERFORM pg_temp.demo_projekt_plan(p, 'Werkplan Balkonanlage Lindenhof', 40);
    PERFORM pg_temp.demo_mail('OUT', buero, 'kunde2@example.com', 'Auftragsbestätigung Balkonanlage Lindenhof',
        E'Sehr geehrte Damen und Herren,\n\nvielen Dank für Ihren Auftrag. Die Auftragsbestätigung finden Sie im Anhang.\n\nViele Grüße\nMax Mustermann',
        (CURRENT_DATE - 49) + time '08:50', p, NULL, NULL, NULL, ab);
    PERFORM pg_temp.demo_mail('IN', 'kunde2@example.com', buero, 'Abnahme Balkonanlage Lindenhof',
        E'Guten Tag Herr Mustermann,\n\npasst Ihnen die Abnahme am Freitag um 10 Uhr? Ich bringe das Protokoll mit.\n\nViele Grüße\nProbe, Bauleitung',
        (CURRENT_DATE - 4) + time '16:40', p, NULL, NULL);

    -- Zaun Bauhof Musterdorf ---------------------------------------------------
    p := pg_temp.demo_projekt('Zaun Bauhof Musterdorf', '1005', 35,
        '120 m Stabgitterzaun 1,4 m hoch in RAL 6005 rund um den Bauhof, dazu ein zweiflügeliges Drehtor an der Zufahrt.',
        'Zaunanlage', 120);
    SELECT kunden_id INTO kd FROM projekt WHERE id = p;
    ag := pg_temp.demo_dokument('ANGEBOT', CURRENT_DATE - 40, p, NULL, kd, NULL, 'Zaun Bauhof Musterdorf',
        '[{"t":"Stabgitterzaun 1,4 m hoch","b":"Doppelstabmatte 8/6/8, RAL 6005, Pfosten einbetoniert.","m":120,"e":"lfm","p":96},
          {"t":"Drehtor zweiflügelig 3,5 m","b":"Inklusive Pfosten, Bodenriegel und Schloss.","m":1,"e":"Stk","p":3950}]');
    ab := pg_temp.demo_dokument('AUFTRAGSBESTAETIGUNG', CURRENT_DATE - 35, p, NULL, kd, ag, 'Zaun Bauhof Musterdorf',
        '[{"t":"Stabgitterzaun 1,4 m hoch","b":"Doppelstabmatte 8/6/8, RAL 6005, Pfosten einbetoniert.","m":120,"e":"lfm","p":96},
          {"t":"Drehtor zweiflügelig 3,5 m","b":"Inklusive Pfosten, Bodenriegel und Schloss.","m":1,"e":"Stk","p":3950}]');
    PERFORM pg_temp.demo_dokument('ABSCHLAGSRECHNUNG', CURRENT_DATE - 10, p, NULL, kd, ab, '1. Abschlag Zaun Bauhof Musterdorf',
        '[{"t":"1. Abschlag laut Auftragsbestätigung","b":"Zaunmatten geliefert, 60 m gesetzt.","m":1,"e":"psch","p":6000}]',
        p_bezahlt => true, p_abschlag => 1);
    INSERT INTO materialkosten (projekt_id, lieferant_id, beschreibung, betrag, rechnungsnummer)
    SELECT p, l.id, m.text, m.betrag, m.nr
    FROM (VALUES ('Stahlhandel Beispiel KG', 'Doppelstabmatten und Pfosten', 2650.00, 'SB-24071'),
                 ('Verzinkerei Probe', 'Drehtor feuerverzinken', 410.00, 'VZ-8101')) AS m(lieferant, text, betrag, nr)
    JOIN lieferanten l ON l.lieferantenname = m.lieferant;
    PERFORM pg_temp.demo_projekt_notiz(p, 'Max', 34, 'Auftrag vom Bauamt da. Tore in RAL 6005 wie der Zaun.');
    PERFORM pg_temp.demo_projekt_notiz(p, 'Paul', 15, '60 m Zaun gesetzt, Pfosten einbetoniert. Beton reicht noch für den Rest.');
    PERFORM pg_temp.demo_projekt_notiz(p, 'Jonas', 3, 'Restliche Matten montiert, das Tor kommt nächste Woche aus der Verzinkerei.');
    PERFORM pg_temp.demo_projekt_plan(p, 'Lageplan Zaun Bauhof', 34);
    mail := pg_temp.demo_mail('IN', 'kunde5@example.com', buero, 'Farbe der Tore am Bauhof',
        E'Sehr geehrter Herr Mustermann,\n\nbitte das Tor in derselben Farbe wie den Zaun ausführen (RAL 6005).\n\nMit freundlichen Grüßen\nGemeinde Musterdorf, Bauamt',
        (CURRENT_DATE - 30) + time '11:20', p, NULL, NULL);
    PERFORM pg_temp.demo_mail('OUT', buero, 'kunde5@example.com', 'AW: Farbe der Tore am Bauhof',
        E'Sehr geehrte Damen und Herren,\n\nwird so gemacht, das Tor kommt in RAL 6005.\n\nViele Grüße\nMax Mustermann',
        (CURRENT_DATE - 29) + time '07:45', p, NULL, NULL, mail);

    -- Vordach Beispiel ---------------------------------------------------------
    p := pg_temp.demo_projekt('Vordach Beispiel', '1001', 55,
        'Vordach aus Stahl und Glas über dem Hauseingang, 2,0 x 1,2 m, mit Wandkonsolen und Zugstangen.', 'Vordach', 2.4);
    SELECT kunden_id INTO kd FROM projekt WHERE id = p;
    ag := pg_temp.demo_dokument('ANGEBOT', CURRENT_DATE - 60, p, NULL, kd, NULL, 'Vordach Hauseingang',
        '[{"t":"Vordach Stahl/VSG 2,0 x 1,2 m","b":"Konsolen und Zugstangen feuerverzinkt, Glas VSG 2 x 8 mm.","m":2.4,"e":"m²","p":990},
          {"t":"Montage vor Ort","b":"Zwei Monteure.","m":8,"e":"h","p":65}]');
    ab := pg_temp.demo_dokument('AUFTRAGSBESTAETIGUNG', CURRENT_DATE - 55, p, NULL, kd, ag, 'Vordach Hauseingang',
        '[{"t":"Vordach Stahl/VSG 2,0 x 1,2 m","b":"Konsolen und Zugstangen feuerverzinkt, Glas VSG 2 x 8 mm.","m":2.4,"e":"m²","p":990},
          {"t":"Montage vor Ort","b":"Zwei Monteure.","m":8,"e":"h","p":65}]');
    INSERT INTO materialkosten (projekt_id, lieferant_id, beschreibung, betrag, rechnungsnummer)
    SELECT p, id, 'Flachstahl und Zugstangen', 310.00, 'SB-24085' FROM lieferanten WHERE lieferantenname = 'Stahlhandel Beispiel KG';
    PERFORM pg_temp.demo_projekt_notiz(p, 'Max', 54, 'Glas bestellt, Lieferzeit etwa vier Wochen.');
    PERFORM pg_temp.demo_projekt_notiz(p, 'Jonas', 6, 'Stahlteile verzinkt zurück. Montage, sobald das Glas da ist.');
    PERFORM pg_temp.demo_projekt_plan(p, 'Werkplan Vordach', 54);
    PERFORM pg_temp.demo_mail('OUT', buero, 'kunde1@example.com', 'Auftragsbestätigung Vordach Hauseingang',
        E'Sehr geehrte Frau Beispiel,\n\nvielen Dank für Ihren Auftrag. Die Auftragsbestätigung finden Sie im Anhang.\n\nViele Grüße\nMax Mustermann',
        (CURRENT_DATE - 55) + time '09:10', p, NULL, NULL, NULL, ab);
    PERFORM pg_temp.demo_mail('IN', 'kunde1@example.com', buero, 'Montagetermin Vordach',
        E'Hallo Herr Mustermann,\n\nder vorgeschlagene Montagetermin passt mir gut. Ich bin ab 8 Uhr zu Hause.\n\nViele Grüße\nErika Beispiel',
        (CURRENT_DATE - 7) + time '19:02', p, NULL, NULL);

    -- Balkongeländer und Vordach Familie Muster (Angebots-Entwurf) -------------
    -- Ohne Produktkategorie und ohne Zeiten: Hier wird noch nicht gearbeitet
    -- (demo-zeiten-auffuellen.sql bucht nur auf Projekte mit Produktkategorie).
    p := pg_temp.demo_projekt('Balkongeländer und Vordach Familie Muster', '1003', 6,
        'Balkongeländer 8,5 m und Vordach über dem Hauseingang. Farbe wie die Fensterrahmen (RAL 7016).', NULL, NULL);
    SELECT kunden_id INTO kd FROM projekt WHERE id = p;
    PERFORM pg_temp.demo_dokument('ANGEBOT', CURRENT_DATE - 2, p, NULL, kd, NULL, 'Balkongeländer und Vordach',
        '[{"t":"Balkongeländer Flachstahl, feuerverzinkt und pulverbeschichtet","b":"Pfosten Flachstahl 50 x 12, Handlauf Flachstahl 40 x 10, Füllung Lochblech, RAL 7016. Befestigung seitlich an der Balkonplatte.","m":8.5,"e":"lfm","p":410},
          {"t":"Vordach Stahl/VSG 2,0 x 1,2 m","b":"Tragkonstruktion Stahl, feuerverzinkt, Wandkonsolen und Zugstangen, Glas VSG 2 x 8 mm.","m":2.4,"e":"m²","p":990},
          {"t":"Montage vor Ort","b":"Balkongeländer und Vordach, zwei Monteure.","m":14,"e":"h","p":65},
          {"t":"Anfahrt und Kleinmaterial","b":"","m":1,"e":"psch","p":120}]',
        p_versand => false);
    PERFORM pg_temp.demo_projekt_notiz(p, 'Max', 6, 'Anruf: Familie Muster möchte ein Balkongeländer und ein Vordach über dem Hauseingang.');
    PERFORM pg_temp.demo_projekt_notiz(p, 'Max', 3, 'Aufmaß vor Ort: Balkon 8,5 m, Vordach 2,0 x 1,2 m. Wand ist Kalksandstein, Anker passen.');
    PERFORM pg_temp.demo_projekt_notiz(p, 'Max', 2, 'Angebot fertig, wird beim Termin mit Familie Muster besprochen.');
    PERFORM pg_temp.demo_projekt_plan(p, 'Aufmaßblatt Balkon und Vordach', 3);
    mail := pg_temp.demo_mail('IN', 'kunde3@example.com', buero, 'Anfrage Balkongeländer und Vordach',
        E'Guten Tag,\n\nwir möchten unser altes Balkongeländer ersetzen und hätten gern ein Vordach über der Haustür. Können Sie vorbeikommen?\n\nViele Grüße\nFamilie Muster',
        (CURRENT_DATE - 6) + time '18:30', p, NULL, NULL);
    PERFORM pg_temp.demo_mail('OUT', buero, 'kunde3@example.com', 'AW: Anfrage Balkongeländer und Vordach',
        E'Guten Tag Familie Muster,\n\ngern, ich komme am Donnerstag um 16 Uhr zum Aufmaß vorbei.\n\nViele Grüße\nMax Mustermann',
        (CURRENT_DATE - 5) + time '07:55', p, NULL, NULL, mail);

    -- Auftragspreis, wie ihn die App aus Angebot/AB berechnet (AB maßgeblich, sonst Angebot)
    UPDATE projekt pr SET brutto_preis = d.betrag_brutto
    FROM (SELECT DISTINCT ON (projekt_id) projekt_id, betrag_brutto FROM ausgangs_geschaeftsdokument
          WHERE typ IN ('ANGEBOT', 'AUFTRAGSBESTAETIGUNG')
          ORDER BY projekt_id, (typ = 'AUFTRAGSBESTAETIGUNG') DESC, datum DESC) d
    WHERE pr.id = d.projekt_id AND NOT pr.abgeschlossen;

    RAISE NOTICE 'Laufende Projekte geladen: 5 mit Dokumenten, Bautagebuch, Dateien und E-Mails.';
END $$;
