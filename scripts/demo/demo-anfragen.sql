-- Demo: drei Anfragen (Teil nach demo-daten.sql, nur wenn Teil 1 in derselben
-- psql-Sitzung geladen hat). Jede ist so weit, wie eine echte Anfrage nach ein paar Tagen:
-- Beschreibung, verschicktes Angebot (dessen Nummer zeigt die App als Anfragenummer),
-- Notizen im Tagebuch, eine Datei (PDF aus demo-pdfs.sql) und zwei E-Mails: die Anfrage
-- des Kunden und die Antwort mit dem Angebot als Anhang.
--
-- In der Vorführung lässt sich aus einer Anfrage ein Projekt machen: im Projekt-Bereich
-- "Neues Projekt" → "Aus Anfrage". Dabei wandern Dateien, Angebot, Tagebuch und E-Mails
-- ins neue Projekt, die Anfrage verschwindet (Zurücksetzen holt sie wieder).

CREATE OR REPLACE FUNCTION pg_temp.demo_anfrage_notiz(p_anfrage bigint, p_vor_tagen int, p_text text)
RETURNS void AS $f$
    INSERT INTO anfrage_notiz (anfrage_id, mitarbeiter_id, notiz, erstellt_am, mobile_sichtbar, nur_fuer_ersteller)
    VALUES (p_anfrage, pg_temp.demo_ma('Max'), p_text, (CURRENT_DATE - p_vor_tagen) + time '16:10', true, false);
$f$ LANGUAGE sql;

DO $$
DECLARE
    buero CONSTANT text := 'buero@mustermann-metallbau.test';
    a record;
    anf bigint;
    kd bigint;
    ag bigint;
    mail bigint;
BEGIN
    IF current_setting('demo.geladen', true) IS DISTINCT FROM 'ja' THEN
        RAISE NOTICE 'Teil 1 der Demo-Daten wurde nicht geladen, Anfragen werden nicht angelegt.';
        RETURN;
    END IF;

    FOR a IN SELECT * FROM (VALUES
        ('1004', 'Kellertreppe Probe', 10, 6,
         'Geländer an der Kellertreppe, innen, ca. 4 m. Wandseitig ein Handlauf, zur offenen Seite ein Geländer mit Rundstabfüllung. '
         || 'Der Kunde möchte die Montage vor Weihnachten.',
         '[{"t":"Treppengeländer Flachstahl, feuerverzinkt","b":"Pfosten 40 x 10, Handlauf Rundrohr 42,4, Füllung Rundstab.","m":4.2,"e":"lfm","p":289},
           {"t":"Montage vor Ort","b":"Ein Monteur.","m":4,"e":"h","p":65}]',
         'Aufmaßblatt Kellertreppe',
         ARRAY['Telefonat: Herr Probe braucht ein Geländer an der Kellertreppe, Empfehlung von Familie Muster.',
               'Aufmaß gemacht: Lauflänge 4,10 m, Steigung etwa 35 Grad, Wand verputzt.'],
         'Anfrage Geländer Kellertreppe',
         E'Guten Tag,\n\nich brauche ein Geländer an meiner Kellertreppe, etwa 4 m lang. Familie Muster hat Sie empfohlen. Wann könnten Sie vorbeischauen?\n\nViele Grüße\nJan Probe',
         'kunde4@example.com'),
        ('1006', 'Vordach Hauseingang', 14, 9,
         'Vordach mit Glas über der Haustür, etwa 2,0 x 1,2 m. Die Kundin hat Maße und Fotos geschickt, das Aufmaß vor Ort steht noch aus.',
         '[{"t":"Vordach Stahl/VSG 2,0 x 1,2 m","b":"Konsolen und Zugstangen feuerverzinkt, Glas VSG 2 x 8 mm.","m":1,"e":"Stk","p":2380},
           {"t":"Montage vor Ort","b":"Zwei Monteure.","m":6,"e":"h","p":65}]',
         'Maße Hauseingang (von der Kundin)',
         ARRAY['Angebot nach den Maßen der Kundin geschätzt, Aufmaß vor Ort folgt.',
               'Kundin fragt nach Milchglas statt Klarglas, Preis kommt nach dem Aufmaß.'],
         'Anfrage Vordach über der Haustür',
         E'Hallo,\n\nich hätte gern ein Vordach aus Glas über meiner Haustür. Die Maße habe ich schon einmal grob aufgeschrieben, siehe unten: Breite 1,80 m, Höhe bis zur Decke 2,40 m.\n\nViele Grüße\nAnna Exempel',
         'kunde6@example.com'),
        ('1005', 'Zaun Spielplatz', 21, 15,
         'Stabgitterzaun 60 m rund um den neuen Spielplatz, zwei einflügelige Tore. Ausführung in RAL 6005 wie am Bauhof.',
         '[{"t":"Stabgitterzaun 1,2 m hoch","b":"Doppelstabmatte 8/6/8, RAL 6005.","m":60,"e":"lfm","p":96},
           {"t":"Drehtor einflügelig 1,0 m","b":"Mit Schließblech und Feststeller.","m":2,"e":"Stk","p":1450},
           {"t":"Montage vor Ort","b":"Zwei Monteure.","m":24,"e":"h","p":65}]',
         'Lageplan Spielplatz (Bauamt)',
         ARRAY['Bauamt schickt den Lageplan, Begehung mit dem Bauamt vereinbaren.',
               'Angebot raus. Entscheidung fällt in der nächsten Gemeinderatssitzung.'],
         'Anfrage Zaun Spielplatz Musterdorf',
         E'Sehr geehrte Damen und Herren,\n\nfür den neuen Spielplatz an der Schule benötigen wir einen Zaun mit zwei Toren. Den Lageplan senden wir mit.\n\nMit freundlichen Grüßen\nGemeinde Musterdorf, Bauamt',
         'kunde5@example.com')
    ) AS t(kunde, bauvorhaben, vor_tagen, angebot_vor_tagen, beschreibung, positionen, datei, notizen, betreff, text, adresse)
    LOOP
        SELECT id INTO STRICT kd FROM kunde WHERE kundennummer = a.kunde;
        INSERT INTO anfrage (kunde_id, bauvorhaben, kurzbeschreibung, projekt_strasse, projekt_plz, projekt_ort, betrag,
                             anlegedatum, created_at, abgeschlossen, version)
        SELECT kd, a.bauvorhaben, a.beschreibung, k.strasse, k.plz, k.ort, 0, CURRENT_DATE - a.vor_tagen,
               (CURRENT_DATE - a.vor_tagen) + time '09:00', false, 0
        FROM kunde k WHERE k.id = kd
        RETURNING id INTO anf;

        ag := pg_temp.demo_dokument('ANGEBOT', CURRENT_DATE - a.angebot_vor_tagen, NULL, anf, kd, NULL,
                                    a.bauvorhaben, a.positionen::jsonb);
        -- Wie die App: Der Betrag der Anfrage folgt dem Angebot
        UPDATE anfrage SET betrag = (SELECT betrag_brutto FROM ausgangs_geschaeftsdokument WHERE id = ag) WHERE id = anf;

        PERFORM pg_temp.demo_anfrage_notiz(anf, a.vor_tagen, a.notizen[1]);
        PERFORM pg_temp.demo_anfrage_notiz(anf, a.angebot_vor_tagen, a.notizen[2]);

        INSERT INTO anfrage_dokument (anfrage_id, dokument_gruppe, original_dateiname, gespeicherter_dateiname, dateityp,
                                      upload_datum, uploaded_by_id)
        VALUES (anf, 'PLANUNGSDOKUMENTE', a.datei || '.pdf', 'demo-plan-anfrage-' || anf || '.pdf',
                'application/pdf', CURRENT_DATE - a.vor_tagen + 1, pg_temp.demo_ma('Max'));

        mail := pg_temp.demo_mail('IN', a.adresse, buero, a.betreff, a.text,
                                  (CURRENT_DATE - a.vor_tagen) + time '08:40', NULL, anf, NULL);
        PERFORM pg_temp.demo_mail('OUT', buero, a.adresse, 'AW: ' || a.betreff,
                                  E'Guten Tag,\n\nvielen Dank für Ihre Anfrage. Unser Angebot finden Sie im Anhang. '
                                  || E'Bei Fragen rufen Sie gern an.\n\nViele Grüße\nMax Mustermann\nMustermann Metallbau GmbH',
                                  (CURRENT_DATE - a.angebot_vor_tagen) + time '08:50', NULL, anf, NULL, mail, ag);
    END LOOP;

    RAISE NOTICE 'Anfragen geladen: 3 mit Angebot, Notizen, Datei und E-Mails.';
END $$;
