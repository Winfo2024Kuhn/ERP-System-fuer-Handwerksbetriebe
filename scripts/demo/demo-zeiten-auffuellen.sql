-- Demo: bucht für alle fünf Mitarbeiter jeden Arbeitstag seit Beginn der Zeitkonten bis
-- gestern, an dem sie noch nichts gebucht haben (keine Zeitbuchung, keine Abwesenheit):
-- Die Werkstatt (Jonas, Lena, Paul) 8,5 h (4,5 h vormittags, 4 h nachmittags, Zuschnitt bis
-- Oberfläche), das Büro (Erika Musterfrau, Max Mustermann) vormittags 4,5 h Planung & Aufmaß.
-- Jeder Block geht auf das laufende Projekt, bei dem danach noch am meisten übrig bleibt
-- (Nettopreis − Material − Einkauf − Stunden × Satz; 20 % des Nettopreises bleiben immer als
-- Gewinn). Ist überall das Budget aufgebraucht, oder liegt der Tag vor dem ersten laufenden
-- Projekt, geht er aufs interne Projekt (Aufräumen bzw. Rechnung schreiben). So rutscht kein
-- Projekt in der Nachkalkulation ins Minus.
-- Wer umbenannt oder deaktiviert wurde, bekommt keine Zeiten, alle anderen schon.
-- So zeigt das Zeitkonto keine Fehltage, egal wann die Demo vorgeführt wird. Tage, bevor das
-- erste laufende Projekt begann, hat demo-jahr.sql schon gebucht (hier bleiben sie unberührt);
-- nur Lücken dort nach einer Datumsverschiebung (frei gewordene Feiertage) füllt es aufs interne Projekt.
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
    beginn date;
    tag date;
    offen bigint[];
    intern bigint;
    ag_intern bigint[];
    ziel_p bigint;
    ziel_ppk bigint;
    b record;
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
    -- Aufräumen (Werkstatt) und Rechnung schreiben (Büro) auf dem internen Projekt aus demo-jahr.sql
    SELECT array_agg(a.id ORDER BY a.beschreibung) INTO ag_intern
    FROM arbeitsgang a WHERE a.beschreibung IN ('Aufräumarbeiten', 'Rechnung schreiben');
    SELECT p.id INTO intern FROM projekt p WHERE p.projekt_art = 'INTERN' AND NOT p.abgeschlossen
    ORDER BY p.id LIMIT 1;
    SELECT min(z.gueltig_von) INTO beginn FROM zeitkonto_version z WHERE z.mitarbeiter_id = ANY (leute);

    IF coalesce(array_length(leute, 1), 0) = 0 OR array_length(gaenge, 1) IS DISTINCT FROM 5
       OR array_length(ag_intern, 1) IS DISTINCT FROM 2 OR intern IS NULL OR beginn IS NULL THEN
        RAISE NOTICE 'Demo-Mitarbeiter, Arbeitsgänge oder das interne Projekt fehlen, Zeiten werden nicht aufgefüllt.';
        RETURN;
    END IF;

    -- Gewinn, Wagnis und interne Quote des Stundensatz-Rechners für ein neues Jahr übernehmen
    INSERT INTO stundensatz_kalkulation (jahr, interne_quote_prozent, gewinn_prozent, wagnis_prozent, version)
    SELECT EXTRACT(YEAR FROM CURRENT_DATE)::int, s.interne_quote_prozent, s.gewinn_prozent, s.wagnis_prozent, 0
    FROM stundensatz_kalkulation s ORDER BY s.jahr DESC LIMIT 1
    ON CONFLICT DO NOTHING;

    -- Nach dem Zurücksetzen mit Datumsverschiebung stehen Feiertage weiter fest im Kalender, die
    -- Buchungen sind aber gewandert: Füll-Stunden (Regie-, internes und laufende Projekte) und
    -- Abwesenheiten, die jetzt auf einem Feiertag liegen, fallen weg. Abgeschlossene Festpreis-
    -- Projekte bleiben unberührt (ihre Stunden sind die Grundlage der Zeit-Vorhersage).
    DELETE FROM zeitbuchung z USING projekt p, feiertag f
    WHERE p.id = z.projekt_id AND (p.projekt_art IN ('REGIE', 'INTERN') OR NOT p.abgeschlossen)
      AND f.aktiv AND f.datum = z.start_zeit::date AND z.mitarbeiter_id = ANY (leute);
    DELETE FROM abwesenheit a USING feiertag f
    WHERE f.aktiv AND f.datum = a.datum AND a.mitarbeiter_id = ANY (leute);

    -- Kostenstellen-Anteile ohne Verteilung zählen im Stundensatz-Rechner im Jahr ihres Startjahrs.
    -- Die Datumsverschiebung schiebt die Rechnung, aber nicht diese Jahreszahl: neu setzen.
    UPDATE lieferant_dokument_projekt_anteil a
    SET streckung_start_jahr = EXTRACT(YEAR FROM g.dokument_datum)::int
    FROM lieferant_geschaeftsdokument g
    WHERE g.id = a.dokument_id AND a.kostenstelle_id IS NOT NULL AND coalesce(a.streckung_jahre, 1) <= 1
      AND a.streckung_start_jahr IS DISTINCT FROM EXTRACT(YEAR FROM g.dokument_datum)::int;

    -- Stundensätze für ein neues Jahr (der Ausgangsstand kann aus dem Vorjahr stammen)
    INSERT INTO arbeitsgang_stundensatz (arbeitsgang_id, jahr, satz)
    SELECT a.id, j.jahr,
           (SELECT s.satz FROM arbeitsgang_stundensatz s WHERE s.arbeitsgang_id = a.id ORDER BY s.jahr DESC LIMIT 1)
    FROM arbeitsgang a
    CROSS JOIN generate_series(EXTRACT(YEAR FROM beginn)::int, EXTRACT(YEAR FROM CURRENT_DATE)::int) AS j(jahr)
    WHERE a.id = ANY (gaenge || ag_intern)
      AND EXISTS (SELECT 1 FROM arbeitsgang_stundensatz s WHERE s.arbeitsgang_id = a.id)
      AND NOT EXISTS (SELECT 1 FROM arbeitsgang_stundensatz s WHERE s.arbeitsgang_id = a.id AND s.jahr = j.jahr);

    FOR tag IN SELECT g::date FROM generate_series(beginn, CURRENT_DATE - 1, interval '1 day') AS g LOOP
        CONTINUE WHEN EXTRACT(ISODOW FROM tag) > 5 OR EXISTS (SELECT 1 FROM feiertag f WHERE f.datum = tag AND f.aktiv);
        -- Laufende Projekte mit Produktkategorie (das Angebots-Projekt hat bewusst keine)
        SELECT array_agg(pp.id ORDER BY p2.anlegedatum, pp.id) INTO offen
        FROM projekt p2 JOIN projekt_produktkategorie pp ON pp.projekt_id = p2.id
        WHERE NOT p2.abgeschlossen AND p2.anlegedatum <= tag;
        i := 0;
        FOREACH ma IN ARRAY leute LOOP
            i := i + 1;
            CONTINUE WHEN EXISTS (SELECT 1 FROM zeitbuchung z WHERE z.mitarbeiter_id = ma
                                     AND z.start_zeit >= tag AND z.start_zeit < tag + 1)
                       OR EXISTS (SELECT 1 FROM abwesenheit a WHERE a.mitarbeiter_id = ma AND a.datum = tag);
            -- Büro: vormittags 4,5 h Planung & Aufmaß; Werkstatt: 4,5 h und 4 h im Wechsel der Arbeitsgänge
            FOR b IN SELECT * FROM (VALUES
                        (time '07:00', 4.5, CASE WHEN ma = ANY (coalesce(buero, '{}')) THEN gaenge[1]
                                                 ELSE gaenge[2 + (i + EXTRACT(DOY FROM tag)::int) % 4] END),
                        (time '12:00', 4.0, gaenge[2 + (i + EXTRACT(DOY FROM tag)::int + 1) % 4])) AS t(von, std, ag)
                     WHERE t.von = time '07:00' OR NOT ma = ANY (coalesce(buero, '{}')) LOOP
                -- Das laufende Projekt, bei dem nach diesem Block noch am meisten übrig bleibt: Netto-
                -- preis − Material − Einkauf − gebuchte Stunden × Satz, 20 % des Nettopreises bleiben
                -- immer als Gewinn. Passt der Block nirgends mehr hinein, geht er aufs interne Projekt.
                -- (Ware aus dem Lager zieht die Projektseite auch ab; die laufenden Demo-Projekte haben keine.)
                ziel_p := NULL;
                ziel_ppk := NULL;
                SELECT pp.projekt_id, pp.id INTO ziel_p, ziel_ppk
                FROM projekt_produktkategorie pp
                JOIN projekt p2 ON p2.id = pp.projekt_id
                CROSS JOIN LATERAL (
                    SELECT coalesce(p2.brutto_preis, 0) / 1.19 * 0.8
                           - coalesce((SELECT sum(m.betrag) FROM materialkosten m WHERE m.projekt_id = p2.id), 0)
                           - coalesce((SELECT sum(a.berechneter_betrag) FROM lieferant_dokument_projekt_anteil a
                                       WHERE a.projekt_id = p2.id), 0)
                           - coalesce((SELECT sum(z.anzahl_in_stunden * s.satz) FROM zeitbuchung z
                                       JOIN arbeitsgang_stundensatz s ON s.id = z.arbeitsgang_stundensatz_id
                                       WHERE z.projekt_id = p2.id), 0) AS uebrig) r
                WHERE pp.id = ANY (coalesce(offen, '{}'))
                  AND r.uebrig >= b.std * (SELECT s.satz FROM arbeitsgang_stundensatz s
                                           WHERE s.arbeitsgang_id = b.ag AND s.jahr = EXTRACT(YEAR FROM tag)::int)
                ORDER BY r.uebrig DESC, pp.id
                LIMIT 1;
                IF ziel_p IS NULL THEN
                    ziel_p := intern;
                    b.ag := CASE WHEN ma = ANY (coalesce(buero, '{}')) THEN ag_intern[2] ELSE ag_intern[1] END;
                END IF;
                INSERT INTO zeitbuchung (mitarbeiter_id, projekt_id, projekt_produktkategorie_id, arbeitsgang_id,
                                         arbeitsgang_stundensatz_id, start_zeit, ende_zeit, anzahl_in_stunden, typ,
                                         erfasst_via, erfasst_am, erfasst_von_mitarbeiter_id, version)
                SELECT ma, ziel_p, ziel_ppk, b.ag, s.id, tag + b.von, tag + b.von + b.std * interval '1 hour', b.std,
                       'ARBEIT', 'MOBILE_APP', tag + b.von + b.std * interval '1 hour', ma, 0
                FROM arbeitsgang_stundensatz s
                WHERE s.arbeitsgang_id = b.ag AND s.jahr = EXTRACT(YEAR FROM tag)::int;
            END LOOP;
            gebucht := gebucht + 1;
        END LOOP;
    END LOOP;

    -- Zwischengespeicherte Monats-Salden kennen die neuen Buchungen nicht; das ERP rechnet sie neu
    IF gebucht > 0 THEN
        DELETE FROM monats_saldo;
    END IF;
    RAISE NOTICE 'Zeiten aufgefüllt: % Tage (je Mitarbeiter gezählt).', gebucht;
END $$;
