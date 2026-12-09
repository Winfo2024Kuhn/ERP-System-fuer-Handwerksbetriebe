-- Demo: bucht für alle fünf Mitarbeiter jeden Arbeitstag seit Beginn der Zeitkonten bis
-- gestern, an dem sie noch nichts gebucht haben (keine Zeitbuchung, keine Abwesenheit):
-- Die Werkstatt (Jonas, Lena, Paul) 8,5 h: vormittags Neubau Wohnanlage Hafen, nachmittags
-- reihum die übrigen laufenden Projekte, Zuschnitt bis Oberfläche. Das Büro (Erika Musterfrau,
-- Max Mustermann) nur vormittags 4,5 h Planung & Aufmaß auf eines der laufenden Projekte,
-- damit die Nachkalkulation der laufenden Projekte nicht ins Minus kippt.
-- Wer umbenannt oder deaktiviert wurde, bekommt keine Zeiten, alle anderen schon.
-- So zeigt das Zeitkonto keine Fehltage, egal wann die Demo vorgeführt wird. Tage, bevor das
-- erste laufende Projekt begann, hat demo-jahr.sql schon gebucht (hier bleiben sie unberührt).
-- Außerdem legt es fehlende Lohnabrechnungen bis zum Vormonat an (Erfolgsanalyse, Stundensatz-Rechner).
--
-- Läuft beim ersten Laden (scripts/demo/demo-starten.sh, nach demo-daten.sql) und nach
-- jedem Zurücksetzen (scripts/demo/demo-zuruecksetzen.sh), wenn der gespeicherte
-- Ausgangsstand älter als heute ist. Mehrfach ausführbar: Gebuchte Tage bleiben, wie sie sind.
-- Nur in einer Demo-Datenbank: Sie wird am Kennzeichen demo.instanz in system_setting
-- (bzw. bei älteren Ständen am festen Demo-Anmelde-Code von Jonas Beispiel) erkannt,
-- sonst ändert das Skript nichts.

DO $$
DECLARE
    demo_code_hash CONSTANT text :=
        encode(sha256(convert_to('de300000-0000-4000-8000-000000000001', 'UTF8')), 'hex');
    leute bigint[];
    buero bigint[];
    gaenge bigint[];
    neubau_ppk bigint;
    beginn date;
    tag date;
    offen bigint[];
    ma bigint;
    i int;
    gebucht int := 0;
BEGIN
    -- Demo-Datenbank: Kennzeichen demo.instanz (seit es das gibt) oder, für ältere
    -- Ausgangsstände ohne Kennzeichen, der feste Demo-Anmelde-Code von Jonas Beispiel.
    -- Beides gibt es in keiner echten Installation.
    IF NOT EXISTS (SELECT 1 FROM system_setting WHERE setting_key = 'demo.instanz' AND setting_value = 'erp-demo')
       AND NOT EXISTS (SELECT 1 FROM mitarbeiter WHERE anmelde_code_hash = demo_code_hash) THEN
        RAISE NOTICE 'Keine Demo-Datenbank, Zeiten werden nicht aufgefüllt.';
        RETURN;
    END IF;

    SELECT array_agg(m.id ORDER BY array_position(ARRAY['Jonas', 'Lena', 'Paul'], m.vorname::text)) INTO leute
    FROM mitarbeiter m
    WHERE m.art = 'MENSCH' AND m.aktiv
      AND (m.vorname, m.nachname) IN (('Jonas', 'Beispiel'), ('Lena', 'Probe'), ('Paul', 'Platzhalter'));
    SELECT array_agg(m.id ORDER BY m.vorname) INTO buero
    FROM mitarbeiter m
    WHERE m.art = 'MENSCH' AND m.aktiv
      AND (m.vorname, m.nachname) IN (('Erika', 'Musterfrau'), ('Max', 'Mustermann'));
    IF coalesce(array_length(leute, 1), 0) + coalesce(array_length(buero, 1), 0) < 5 THEN
        RAISE NOTICE 'Nicht alle fünf Demo-Mitarbeiter gefunden (umbenannt oder deaktiviert), sie bekommen keine Zeiten.';
    END IF;
    -- Werkstatt zuerst, dann Büro: Die Werkstatt rechnet reihum mit ihrer Position i
    leute := coalesce(leute, '{}') || coalesce(buero, '{}');

    -- Lohnabrechnungen bis zum Vormonat für alle mit Zeitkonto (der Chef bekommt keine): Brutto =
    -- Stundenlohn × Wochenstunden × 13 / 3 (Monatsdurchschnitt). Monate mit Abrechnung bleiben, wie
    -- sie sind; so wächst die Liste auch nach dem Zurücksetzen mit Datumsverschiebung lückenlos mit.
    INSERT INTO lohnabrechnung (mitarbeiter_id, jahr, monat, bruttolohn, nettolohn, status, import_datum)
    SELECT m.id, EXTRACT(YEAR FROM mo)::int, EXTRACT(MONTH FROM mo)::int,
           round(m.stundenlohn * w.stunden * 13 / 3, 2), round(m.stundenlohn * w.stunden * 13 / 3 * 0.66, 2),
           'VON_HAND', (mo + interval '1 month 4 days') + time '10:00'
    FROM mitarbeiter m
    JOIN LATERAL (SELECT z.montag_stunden + z.dienstag_stunden + z.mittwoch_stunden + z.donnerstag_stunden
                         + z.freitag_stunden AS stunden
                  FROM zeitkonto_version z WHERE z.mitarbeiter_id = m.id
                  ORDER BY z.gueltig_von DESC LIMIT 1) w ON true
    CROSS JOIN LATERAL generate_series(date_trunc('month', m.eintrittsdatum),
                                       date_trunc('month', CURRENT_DATE) - interval '1 month', interval '1 month') AS mo
    WHERE m.id = ANY (leute) AND m.stundenlohn > 0 AND m.eintrittsdatum IS NOT NULL
      AND NOT EXISTS (SELECT 1 FROM lohnabrechnung l WHERE l.mitarbeiter_id = m.id
                         AND l.jahr = EXTRACT(YEAR FROM mo)::int AND l.monat = EXTRACT(MONTH FROM mo)::int);
    SELECT array_agg(a.id ORDER BY array_position(ARRAY['Planung & Aufmaß', 'Zuschnitt', 'Schweißen', 'Montage', 'Oberfläche'],
                                                  a.beschreibung::text)) INTO gaenge
    FROM arbeitsgang a
    WHERE a.beschreibung IN ('Planung & Aufmaß', 'Zuschnitt', 'Schweißen', 'Montage', 'Oberfläche');
    SELECT pp.id INTO neubau_ppk
    FROM projekt p JOIN projekt_produktkategorie pp ON pp.projekt_id = p.id
    WHERE p.bauvorhaben = 'Neubau Wohnanlage Hafen, Haus B' AND NOT p.abgeschlossen
    ORDER BY pp.id LIMIT 1;
    SELECT min(z.gueltig_von) INTO beginn FROM zeitkonto_version z WHERE z.mitarbeiter_id = ANY (leute);

    IF coalesce(array_length(leute, 1), 0) = 0 OR array_length(gaenge, 1) IS DISTINCT FROM 5
       OR neubau_ppk IS NULL OR beginn IS NULL THEN
        RAISE NOTICE 'Demo-Mitarbeiter, Arbeitsgänge oder Neubau-Projekt fehlen, Zeiten werden nicht aufgefüllt.';
        RETURN;
    END IF;

    -- Gewinn, Wagnis und interne Quote des Stundensatz-Rechners für ein neues Jahr übernehmen
    INSERT INTO stundensatz_kalkulation (jahr, interne_quote_prozent, gewinn_prozent, wagnis_prozent, version)
    SELECT EXTRACT(YEAR FROM CURRENT_DATE)::int, s.interne_quote_prozent, s.gewinn_prozent, s.wagnis_prozent, 0
    FROM stundensatz_kalkulation s ORDER BY s.jahr DESC LIMIT 1
    ON CONFLICT DO NOTHING;

    -- Nach dem Zurücksetzen mit Datumsverschiebung stehen Feiertage weiter fest im Kalender, die
    -- Buchungen sind aber gewandert: Füll-Stunden (Regie- und internes Projekt) und Abwesenheiten,
    -- die jetzt auf einem Feiertag liegen, fallen weg. Festpreis-Projekte bleiben unberührt
    -- (ihre Stunden sind die Grundlage der Zeit-Vorhersage).
    DELETE FROM zeitbuchung z USING projekt p, feiertag f
    WHERE p.id = z.projekt_id AND p.projekt_art IN ('REGIE', 'INTERN')
      AND f.aktiv AND f.datum = z.start_zeit::date AND z.mitarbeiter_id = ANY (leute);
    DELETE FROM abwesenheit a USING feiertag f
    WHERE f.aktiv AND f.datum = a.datum AND a.mitarbeiter_id = ANY (leute);

    -- Stundensätze für ein neues Jahr (der Ausgangsstand kann aus dem Vorjahr stammen)
    INSERT INTO arbeitsgang_stundensatz (arbeitsgang_id, jahr, satz)
    SELECT a.id, j.jahr,
           (SELECT s.satz FROM arbeitsgang_stundensatz s WHERE s.arbeitsgang_id = a.id ORDER BY s.jahr DESC LIMIT 1)
    FROM arbeitsgang a
    CROSS JOIN generate_series(EXTRACT(YEAR FROM beginn)::int, EXTRACT(YEAR FROM CURRENT_DATE)::int) AS j(jahr)
    WHERE a.id = ANY (gaenge)
      AND EXISTS (SELECT 1 FROM arbeitsgang_stundensatz s WHERE s.arbeitsgang_id = a.id)
      AND NOT EXISTS (SELECT 1 FROM arbeitsgang_stundensatz s WHERE s.arbeitsgang_id = a.id AND s.jahr = j.jahr);

    FOR tag IN SELECT g::date FROM generate_series(beginn, CURRENT_DATE - 1, interval '1 day') AS g LOOP
        CONTINUE WHEN EXTRACT(ISODOW FROM tag) > 5 OR EXISTS (SELECT 1 FROM feiertag f WHERE f.datum = tag AND f.aktiv);
        -- Laufende Projekte mit Produktkategorie (das Angebots-Projekt hat bewusst keine)
        SELECT array_agg(pp.id ORDER BY p2.anlegedatum, pp.id) INTO offen
        FROM projekt p2 JOIN projekt_produktkategorie pp ON pp.projekt_id = p2.id
        WHERE NOT p2.abgeschlossen AND p2.anlegedatum <= tag;
        IF offen IS NULL THEN
            -- Vor den laufenden Projekten (frei gewordener Tag nach einer Datumsverschiebung): auf den
            -- jüngsten Regie-Auftrag aus demo-jahr.sql, der an dem Tag schon lief, Werkstatt 8 h, Büro 4,5 h Planung & Aufmaß
            INSERT INTO zeitbuchung (mitarbeiter_id, projekt_id, arbeitsgang_id, arbeitsgang_stundensatz_id,
                                     start_zeit, ende_zeit, anzahl_in_stunden, typ, erfasst_via, erfasst_am,
                                     erfasst_von_mitarbeiter_id, version)
            SELECT l.ma, r.id, b.ag, s.id, tag + b.von, tag + b.von + b.std * interval '1 hour', b.std, 'ARBEIT',
                   'MOBILE_APP', tag + b.von + b.std * interval '1 hour', l.ma, 0
            FROM unnest(leute) WITH ORDINALITY AS l(ma, i)
            CROSS JOIN LATERAL (SELECT p.id FROM projekt p
                                WHERE p.projekt_art = 'REGIE' AND p.anlegedatum <= tag
                                ORDER BY p.anlegedatum DESC, p.id LIMIT 1) r
            CROSS JOIN LATERAL (VALUES (time '07:00', 4.5,
                                        CASE WHEN l.ma = ANY (coalesce(buero, '{}')) THEN gaenge[1] ELSE gaenge[2 + (l.i::int % 4)] END),
                                       (time '12:00', 3.5, gaenge[2 + ((l.i::int + 1) % 4)])) AS b(von, std, ag)
            JOIN arbeitsgang_stundensatz s ON s.arbeitsgang_id = b.ag AND s.jahr = EXTRACT(YEAR FROM tag)::int
            WHERE (b.von = time '07:00' OR NOT l.ma = ANY (coalesce(buero, '{}')))
              AND NOT EXISTS (SELECT 1 FROM zeitbuchung z WHERE z.mitarbeiter_id = l.ma
                                 AND z.start_zeit >= tag AND z.start_zeit < tag + 1)
              AND NOT EXISTS (SELECT 1 FROM abwesenheit a WHERE a.mitarbeiter_id = l.ma AND a.datum = tag);
            GET DIAGNOSTICS i = ROW_COUNT;
            gebucht := gebucht + i;  -- Buchungen (Werkstatt zwei je Tag), nur für die Meldung
            CONTINUE;
        END IF;
        i := 0;
        FOREACH ma IN ARRAY leute LOOP
            i := i + 1;
            CONTINUE WHEN EXISTS (SELECT 1 FROM zeitbuchung z WHERE z.mitarbeiter_id = ma
                                     AND z.start_zeit >= tag AND z.start_zeit < tag + 1)
                       OR EXISTS (SELECT 1 FROM abwesenheit a WHERE a.mitarbeiter_id = ma AND a.datum = tag);
            IF ma = ANY (coalesce(buero, '{}')) THEN
                -- Büro: vormittags Planung & Aufmaß, reihum auf die laufenden Projekte
                INSERT INTO zeitbuchung (mitarbeiter_id, projekt_id, projekt_produktkategorie_id, arbeitsgang_id,
                                         arbeitsgang_stundensatz_id, start_zeit, ende_zeit, anzahl_in_stunden, typ,
                                         erfasst_via, erfasst_am, erfasst_von_mitarbeiter_id, version)
                SELECT ma, pp.projekt_id, pp.id, gaenge[1], s.id, tag + time '07:00', tag + time '11:30', 4.5,
                       'ARBEIT', 'MOBILE_APP', tag + time '11:30', ma, 0
                FROM projekt_produktkategorie pp
                JOIN arbeitsgang_stundensatz s ON s.arbeitsgang_id = gaenge[1] AND s.jahr = EXTRACT(YEAR FROM tag)::int
                WHERE pp.id = offen[1 + (EXTRACT(DOY FROM tag)::int + i) % array_length(offen, 1)];
                gebucht := gebucht + 1;
                CONTINUE;
            END IF;
            INSERT INTO zeitbuchung (mitarbeiter_id, projekt_id, projekt_produktkategorie_id, arbeitsgang_id,
                                     arbeitsgang_stundensatz_id, start_zeit, ende_zeit, anzahl_in_stunden, typ,
                                     erfasst_via, erfasst_am, erfasst_von_mitarbeiter_id, version)
            SELECT ma, pp.projekt_id, pp.id, b.ag, s.id, tag + b.von, tag + b.bis,
                   EXTRACT(EPOCH FROM b.bis - b.von) / 3600, 'ARBEIT', 'MOBILE_APP', tag + b.bis, ma, 0
            FROM (VALUES (neubau_ppk, time '07:00', time '11:30', gaenge[2 + (i + EXTRACT(DOY FROM tag)::int) % 4]),
                         (offen[1 + (EXTRACT(DOY FROM tag)::int + i * 3 + 1) % array_length(offen, 1)],
                          time '12:00', time '16:00', gaenge[2 + (i + EXTRACT(DOY FROM tag)::int + 1) % 4])
                 ) AS b(ppk_id, von, bis, ag)
            JOIN projekt_produktkategorie pp ON pp.id = b.ppk_id
            JOIN arbeitsgang_stundensatz s ON s.arbeitsgang_id = b.ag AND s.jahr = EXTRACT(YEAR FROM tag)::int;
            gebucht := gebucht + 1;
        END LOOP;
    END LOOP;

    -- Zwischengespeicherte Monats-Salden kennen die neuen Buchungen nicht; das ERP rechnet sie neu
    IF gebucht > 0 THEN
        DELETE FROM monats_saldo;
    END IF;
    RAISE NOTICE 'Zeiten aufgefüllt: % Tage (je Mitarbeiter gezählt).', gebucht;
END $$;
