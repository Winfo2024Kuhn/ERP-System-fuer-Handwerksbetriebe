-- Demo: Termine (Teil nach den Projekten und Anfragen, nur wenn Teil 1 in derselben
-- psql-Sitzung geladen hat): laufende und die zwei folgenden Wochen, vor allem für
-- Max Mustermann. Sie stehen im Terminkalender am PC und im Kalender der Handy-App
-- (/api/kalender/mobile: Termine, die jemand angelegt hat oder an denen er teilnimmt,
-- dazu Firmentermine ohne Ersteller und Teilnehmer). Jeder laufende Auftrag und jede
-- Anfrage hat einen Termin. Tage relativ zum Montag der laufenden Woche; fällt einer
-- auf ein Wochenende oder einen Feiertag, rückt er auf den nächsten Arbeitstag.

DO $$
DECLARE
    ma_max bigint; ma_jonas bigint; ma_lena bigint; ma_paul bigint;
    t record;
    tag date;
    termin bigint;
    montag CONSTANT date := date_trunc('week', CURRENT_DATE)::date;
BEGIN
    IF current_setting('demo.geladen', true) IS DISTINCT FROM 'ja' THEN
        RETURN;
    END IF;
    ma_max := pg_temp.demo_ma('Max');
    ma_jonas := pg_temp.demo_ma('Jonas');
    ma_lena := pg_temp.demo_ma('Lena');
    ma_paul := pg_temp.demo_ma('Paul');

    FOR t IN SELECT * FROM (VALUES
        (0, time '07:30', time '08:00', 'Baubesprechung Neubau Hafen, Haus B', 'Stand Balkongeländer, Termine Außentreppen', '#2563eb',
         'Neubau Wohnanlage Hafen, Haus B', NULL, NULL, NULL, 'Max,Jonas,Lena'),
        (1, time '09:00', time '10:30', 'Aufmaß beim Kunden: Vordach Hauseingang', 'Breite Haustür und Wandaufbau prüfen, Glasart besprechen', '#7c3aed',
         NULL, '1006', NULL, 'Vordach Hauseingang', 'Max'),
        (3, time '13:00', time '14:00', 'Lieferung Verzinkerei: Geländer Lindenhof', 'Feuerverzinkte und pulverbeschichtete Teile, Abladen mit Stapler', '#ea580c',
         'Balkonanlage Lindenhof', NULL, 'Verzinkerei Probe', NULL, 'Max,Paul'),
        (4, time '10:00', time '11:30', 'Abnahme Balkonanlage Lindenhof', 'Mit dem Bauleiter, Abnahmeprotokoll mitnehmen', '#16a34a',
         'Balkonanlage Lindenhof', '1002', NULL, NULL, 'Max,Jonas'),
        (7, NULL, NULL, 'Montage Treppengeländer Lindenhof', 'Geländer an der Montagetreppe setzen', '#dc2626',
         'Balkonanlage Lindenhof', NULL, NULL, NULL, 'Max,Jonas,Lena'),
        (8, time '08:00', time '12:00', 'Montage Vordach Beispiel', 'Glas mit dem Sauger setzen, zu zweit', '#dc2626',
         'Vordach Beispiel', '1001', NULL, NULL, 'Jonas,Paul'),
        (9, time '08:00', time '09:00', 'Kellertreppe: Angebot besprechen', 'Bei Herrn Probe, Farbe und Handlauf klären', '#7c3aed',
         NULL, '1004', NULL, 'Kellertreppe Probe', 'Max'),
        (10, time '14:00', time '15:00', 'Familie Muster: Angebot besprechen', 'Balkongeländer und Vordach, Farbe und Glas festlegen', '#db2777',
         'Balkongeländer und Vordach Familie Muster', '1003', NULL, NULL, 'Max'),
        (11, time '07:00', time '15:00', 'Tor setzen Zaun Bauhof', 'Drehtor aus der Verzinkerei mitnehmen', '#dc2626',
         'Zaun Bauhof Musterdorf', '1005', NULL, NULL, 'Max,Paul,Lena'),
        (15, time '07:30', time '08:00', 'Baubesprechung Neubau Hafen, Haus B', 'Montageplan Außentreppen', '#2563eb',
         'Neubau Wohnanlage Hafen, Haus B', NULL, NULL, NULL, 'Max,Jonas,Lena'),
        (17, time '09:00', time '12:00', 'Begehung Spielplatz mit dem Bauamt', 'Zaunverlauf abgehen, Torbreiten messen', '#7c3aed',
         NULL, '1005', NULL, 'Zaun Spielplatz', 'Max,Paul'),
        (18, NULL, NULL, 'Werkstatt aufräumen und Inventur', 'Für alle', '#ca8a04',
         NULL, NULL, NULL, NULL, '')
    ) AS v(versatz, von, bis, titel, beschreibung, farbe, projekt, kunde, lieferant, anfrage, leute) LOOP
        tag := montag + t.versatz;
        -- Die Feiertage trägt die App beim Start nach; falls sie noch fehlen, wenigstens
        -- die festen bundesweiten Feiertage und Heiligabend/Silvester auslassen.
        WHILE EXTRACT(ISODOW FROM tag) > 5 OR EXISTS (SELECT 1 FROM feiertag f WHERE f.datum = tag)
              OR to_char(tag, 'MM-DD') IN ('01-01', '05-01', '10-03', '12-24', '12-25', '12-26', '12-31') LOOP
            tag := tag + 1;
        END LOOP;
        INSERT INTO kalender_eintrag (titel, beschreibung, datum, start_zeit, ende_zeit, ganztaegig, farbe,
                                      projekt_id, kunde_id, lieferant_id, anfrage_id, ersteller_id, erstellt_am)
        VALUES (t.titel, t.beschreibung, tag, t.von, t.bis, t.von IS NULL, t.farbe,
                (SELECT id FROM projekt WHERE bauvorhaben = t.projekt),
                (SELECT id FROM kunde WHERE kundennummer = t.kunde),
                (SELECT id FROM lieferanten WHERE lieferantenname = t.lieferant),
                (SELECT id FROM anfrage WHERE bauvorhaben = t.anfrage),
                -- Ohne Ersteller und Teilnehmer ist es ein Firmentermin für alle
                CASE WHEN t.leute = '' THEN NULL ELSE ma_max END,
                now() - interval '5 days')
        RETURNING id INTO termin;
        INSERT INTO kalender_eintrag_teilnehmer (kalender_eintrag_id, mitarbeiter_id)
        SELECT termin, CASE n WHEN 'Max' THEN ma_max WHEN 'Jonas' THEN ma_jonas WHEN 'Lena' THEN ma_lena ELSE ma_paul END
        FROM unnest(string_to_array(t.leute, ',')) AS n
        WHERE n <> '';
    END LOOP;

    RAISE NOTICE 'Termine angelegt: 12 in dieser und den nächsten zwei Wochen.';
END $$;
