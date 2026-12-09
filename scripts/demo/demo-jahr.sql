-- Demo: ein volles Geschäftsjahr (Teil nach demo-abgeschlossen.sql, nur wenn Teil 1 in derselben
-- psql-Sitzung geladen hat). Damit Erfolgsanalyse und Stundensatz-Rechner echte Zahlen zeigen,
-- arbeitet der Betrieb jeden Arbeitstag vom 1. Januar des Vorjahres bis zum Tag, bevor die
-- laufenden Projekte beginnen (demo-laufend.sql, Neubau Hafen vor 60 Tagen). Die Tage danach bis
-- gestern bucht demo-zeiten-auffuellen.sql auf die laufenden Projekte.
--
-- Neben den 30 abgeschlossenen Festpreis-Projekten (demo-abgeschlossen.sql) läuft das Brot-und-
-- Butter-Geschäft über Stunden: je Monat ein Regie-Auftrag für zwei Stammkunden,
--   "Wohnanlagen <Monat>"   Wohnbau Exempel GmbH, Reparaturen und Wartung in den Wohnanlagen
--   "Bauhof & Schulen <Monat>"  Gemeinde Musterdorf, Schlosserarbeiten für Bauhof und Schulen
-- Am Monatsende eine Rechnung über alle gebuchten Stunden (Werkstatt sowie Planung & Aufmaß, je zum
-- Satz des Arbeitsgangs im Jahr) und das Material mit 20 % Aufschlag. Jeder Auftrag schließt damit
-- in der Nachkalkulation mit Gewinn ab (Nettopreis − Stunden × Satz − Einkauf = Materialaufschlag).
-- Das Material kaufen Stahlhandel, Verzinkerei bzw. Schrauben Muster ein (bezahlte
-- Lieferantenrechnungen, dem Auftrag zugeordnet).
--
-- Je Arbeitstag und Person, solange nicht schon gebucht:
--   Werkstatt (Jonas, Lena, Paul)  8 h: vormittags und nachmittags auf einen der beiden Regie-
--                                  Aufträge, freitags nachmittags 3,5 h "Aufräumarbeiten" auf
--                                  das interne Projekt (Werkstatt, Maschinen, Lager).
--   Max Mustermann                 4,5 h Planung & Aufmaß auf die Regie-Aufträge
--   Erika Musterfrau               4,5 h: dienstags und donnerstags Planung & Aufmaß, sonst
--                                  "Rechnung schreiben" auf das interne Projekt (Büro)
-- Tage mit einer Buchung aus den Festpreis-Projekten werden nur bis zum Tagessoll aufgefüllt.
-- Urlaub: Betriebsurlaub zwischen den Jahren (KW 52 und KW 1) und je Person drei weitere Wochen;
-- dazu zwei bis drei Krankheitstage im Jahr.
--
-- Die Rechnungen der letzten zweieinhalb Monate des Zeitraums sind bezahlt wie alle anderen;
-- offene Posten kommen aus den laufenden Projekten.

DO $$
DECLARE
    start CONSTANT date := make_date(EXTRACT(YEAR FROM CURRENT_DATE)::int - 1, 1, 1);
    -- Tag vor dem ersten laufenden Projekt (Neubau Hafen, demo-laufend.sql: CURRENT_DATE - 60)
    ende CONSTANT date := CURRENT_DATE - 61;
    monatsnamen CONSTANT text[] := ARRAY['Januar', 'Februar', 'März', 'April', 'Mai', 'Juni', 'Juli', 'August',
                                         'September', 'Oktober', 'November', 'Dezember'];
    -- Urlaubswochen (ISO-Kalenderwoche) je Person in der Reihenfolge von leute
    -- (KW 53 gibt es nur in manchen Jahren, dann gehört sie zum Betriebsurlaub zwischen den Jahren)
    urlaub CONSTANT int[][] := ARRAY[[1, 14, 31, 32, 52, 53], [1, 18, 33, 34, 52, 53], [1, 22, 29, 30, 52, 53],
                                     [1, 15, 27, 28, 52, 53], [1, 33, 34, 52, 53, 53]];
    leute bigint[];
    ma_erika bigint; ma_max bigint;
    gaenge bigint[];
    ag_planung bigint; ag_aufraeumen bigint; ag_rechnung bigint;
    kd_wohnbau bigint; kd_gemeinde bigint;
    lf_stahl bigint; lf_zink bigint; lf_schrauben bigint;
    intern bigint;
    mo date; monat_ende date; idx int := 0;
    r record;
    e record;
    edatum date;
    tag date; i int; ma bigint;
    soll numeric; h0 numeric; rest numeric;
    regie bigint; ag bigint; von time;
    werkstatt_eur numeric; planung_h numeric; planung_eur numeric;
    stunden numeric; material numeric; rdatum date; dok bigint;
    bloecke int := 0;
BEGIN
    IF current_setting('demo.geladen', true) IS DISTINCT FROM 'ja' THEN
        RAISE NOTICE 'Teil 1 der Demo-Daten wurde nicht geladen, das Geschäftsjahr wird nicht angelegt.';
        RETURN;
    END IF;

    ma_erika := pg_temp.demo_ma('Erika');
    ma_max := pg_temp.demo_ma('Max');
    leute := ARRAY[pg_temp.demo_ma('Jonas'), pg_temp.demo_ma('Lena'), pg_temp.demo_ma('Paul'), ma_erika, ma_max];
    SELECT array_agg(id ORDER BY array_position(ARRAY['Zuschnitt', 'Schweißen', 'Montage', 'Oberfläche'], beschreibung::text))
    INTO gaenge FROM arbeitsgang WHERE beschreibung IN ('Zuschnitt', 'Schweißen', 'Montage', 'Oberfläche');
    SELECT id INTO STRICT ag_planung FROM arbeitsgang WHERE beschreibung = 'Planung & Aufmaß';
    SELECT id INTO STRICT ag_aufraeumen FROM arbeitsgang WHERE beschreibung = 'Aufräumarbeiten';
    SELECT id INTO STRICT ag_rechnung FROM arbeitsgang WHERE beschreibung = 'Rechnung schreiben';
    SELECT id INTO STRICT kd_wohnbau FROM kunde WHERE name = 'Wohnbau Exempel GmbH';
    SELECT id INTO STRICT kd_gemeinde FROM kunde WHERE name = 'Gemeinde Musterdorf';
    SELECT id INTO STRICT lf_stahl FROM lieferanten WHERE lieferantenname = 'Stahlhandel Beispiel KG';
    SELECT id INTO STRICT lf_zink FROM lieferanten WHERE lieferantenname = 'Verzinkerei Probe';
    SELECT id INTO STRICT lf_schrauben FROM lieferanten WHERE lieferantenname = 'Schrauben Muster GmbH';

    -- Internes Projekt: Aufräumen, Maschinenpflege, Büroarbeit. Zählt im Stundensatz-Rechner
    -- als interne Zeit (Projektart INTERN), läuft ohne Ende weiter.
    INSERT INTO projekt (auftragsnummer, bauvorhaben, kurzbeschreibung, kunden_id, strasse, plz, ort, projekt_art,
                         brutto_preis, anlegedatum, abgeschlossen, bezahlt, version)
    VALUES (pg_temp.demo_auftragsnummer(start), 'Werkstatt, Maschinen & Büro (intern)',
            'Aufräumen, Maschinen pflegen, Lager sortieren, Rechnungen schreiben. Wird keinem Kunden berechnet.',
            NULL, 'Musterstraße 1', '12345', 'Musterstadt', 'INTERN', 0, start, false, false, 0)
    RETURNING id INTO intern;

    -- Je Monat zwei Regie-Aufträge; die Arbeitsblöcke sammelt demo_jahr_block und schreibt sie am Ende
    CREATE TEMP TABLE demo_regie (monat date, nr int, projekt bigint, kunde bigint, titel text) ON COMMIT DROP;
    CREATE TEMP TABLE demo_jahr_block (ma bigint, projekt bigint, ag bigint, von timestamp, stunden numeric) ON COMMIT DROP;
    FOR mo IN SELECT g::date FROM generate_series(start, date_trunc('month', ende), interval '1 month') AS g LOOP
        monat_ende := least((mo + interval '1 month - 1 day')::date, ende);
        FOR r IN SELECT * FROM (VALUES
                (1, kd_wohnbau, 'Wohnanlagen ', 'Reparaturen und Wartung in den Wohnanlagen: Geländer, Türen, Briefkastenanlagen, Kellerverschläge.'),
                (2, kd_gemeinde, 'Bauhof & Schulen ', 'Schlosserarbeiten für Bauhof und Schulen: Fahrradständer, Absperrgitter, Reparaturen an Toren und Zäunen.'))
                AS t(nr, kunde, titel, text) LOOP
            INSERT INTO projekt (auftragsnummer, bauvorhaben, kurzbeschreibung, kunden_id, strasse, plz, ort,
                                 projekt_art, brutto_preis, anlegedatum, abgeschlossen, abschlussdatum, bezahlt, version)
            SELECT pg_temp.demo_auftragsnummer(mo),
                   r.titel || monatsnamen[EXTRACT(MONTH FROM mo)::int] || ' ' || EXTRACT(YEAR FROM mo),
                   r.text, k.id, k.strasse, k.plz, k.ort, 'REGIE', 0, mo, true, monat_ende + 3, true, 0
            FROM kunde k WHERE k.id = r.kunde
            RETURNING id INTO regie;
            INSERT INTO demo_regie VALUES (mo, r.nr, regie, r.kunde,
                r.titel || monatsnamen[EXTRACT(MONTH FROM mo)::int] || ' ' || EXTRACT(YEAR FROM mo));
        END LOOP;
    END LOOP;

    -- Arbeitstage
    FOR tag IN SELECT g::date FROM generate_series(start, ende, interval '1 day') AS g LOOP
        CONTINUE WHEN EXTRACT(ISODOW FROM tag) > 5 OR EXISTS (SELECT 1 FROM feiertag f WHERE f.datum = tag AND f.aktiv);
        FOR i IN 1..array_length(leute, 1) LOOP
            ma := leute[i];
            soll := CASE WHEN ma IN (ma_erika, ma_max) THEN 4.5 ELSE 8 END;
            -- Schon auf ein Festpreis-Projekt gebucht: an dem Tag weder Urlaub noch krank
            SELECT coalesce(sum(z.anzahl_in_stunden), 0) INTO h0 FROM zeitbuchung z
            WHERE z.mitarbeiter_id = ma AND z.start_zeit >= tag AND z.start_zeit < tag + 1;
            IF h0 = 0 AND EXTRACT(WEEK FROM tag)::int = ANY (urlaub[i:i][1:6]) THEN
                INSERT INTO abwesenheit (mitarbeiter_id, datum, stunden, typ) VALUES (ma, tag, soll, 'URLAUB');
                CONTINUE;
            END IF;
            IF h0 = 0 AND (EXTRACT(DOY FROM tag)::int * 7 + i * 13) % 131 = 0 THEN
                INSERT INTO abwesenheit (mitarbeiter_id, datum, stunden, typ, notiz)
                VALUES (ma, tag, soll, 'KRANKHEIT', 'Krankmeldung liegt vor');
                CONTINUE;
            END IF;
            rest := soll - h0;
            CONTINUE WHEN rest < 1;
            SELECT d.projekt INTO regie FROM demo_regie d
            WHERE d.monat = date_trunc('month', tag) AND d.nr = 1 + (EXTRACT(DOY FROM tag)::int + i) % 2;

            IF ma = ma_max OR (ma = ma_erika AND EXTRACT(ISODOW FROM tag) IN (2, 4)) THEN
                INSERT INTO demo_jahr_block VALUES (ma, regie, ag_planung, tag + time '07:00' + h0 * interval '1 hour', rest);
            ELSIF ma = ma_erika THEN
                INSERT INTO demo_jahr_block VALUES (ma, intern, ag_rechnung, tag + time '07:00' + h0 * interval '1 hour', rest);
            ELSE
                ag := gaenge[1 + (i + EXTRACT(DOY FROM tag)::int) % 4];
                IF h0 > 0 THEN
                    -- Rest des Tages nach der Festpreis-Buchung (eine halbe Stunde Pause dazwischen)
                    INSERT INTO demo_jahr_block VALUES (ma, regie, ag, tag + time '07:30' + h0 * interval '1 hour', rest);
                ELSE
                    INSERT INTO demo_jahr_block VALUES (ma, regie, ag, tag + time '07:00', 4.5);
                    IF EXTRACT(ISODOW FROM tag) = 5 THEN
                        INSERT INTO demo_jahr_block VALUES (ma, intern, ag_aufraeumen, tag + time '12:00', 3.5);
                    ELSE
                        INSERT INTO demo_jahr_block
                        VALUES (ma, regie, gaenge[1 + (i + EXTRACT(DOY FROM tag)::int + 1) % 4], tag + time '12:00', 3.5);
                    END IF;
                END IF;
            END IF;
        END LOOP;
    END LOOP;

    INSERT INTO zeitbuchung (mitarbeiter_id, projekt_id, projekt_produktkategorie_id, arbeitsgang_id,
                             arbeitsgang_stundensatz_id, start_zeit, ende_zeit, anzahl_in_stunden, typ,
                             erfasst_via, erfasst_am, erfasst_von_mitarbeiter_id, version)
    SELECT b.ma, b.projekt, NULL, b.ag, s.id, b.von, b.von + b.stunden * interval '1 hour', b.stunden, 'ARBEIT',
           'MOBILE_APP', b.von + b.stunden * interval '1 hour', b.ma, 0
    FROM demo_jahr_block b
    JOIN arbeitsgang_stundensatz s ON s.arbeitsgang_id = b.ag AND s.jahr = EXTRACT(YEAR FROM b.von)::int;
    GET DIAGNOSTICS bloecke = ROW_COUNT;

    -- Monatsrechnungen und Materialeinkauf je Regie-Auftrag
    FOR r IN SELECT * FROM demo_regie ORDER BY monat, nr LOOP
        idx := idx + 1;
        monat_ende := least((r.monat + interval '1 month - 1 day')::date, ende);
        -- Stunden zum Satz, mit dem sie gebucht sind (so rechnet auch die Nachkalkulation)
        SELECT coalesce(sum(z.anzahl_in_stunden) FILTER (WHERE z.arbeitsgang_id <> ag_planung), 0),
               coalesce(sum(z.anzahl_in_stunden * s.satz) FILTER (WHERE z.arbeitsgang_id <> ag_planung), 0),
               coalesce(sum(z.anzahl_in_stunden) FILTER (WHERE z.arbeitsgang_id = ag_planung), 0),
               coalesce(sum(z.anzahl_in_stunden * s.satz) FILTER (WHERE z.arbeitsgang_id = ag_planung), 0)
        INTO stunden, werkstatt_eur, planung_h, planung_eur
        FROM zeitbuchung z JOIN arbeitsgang_stundensatz s ON s.id = z.arbeitsgang_stundensatz_id
        WHERE z.projekt_id = r.projekt;
        CONTINUE WHEN stunden = 0;
        material := round(stunden * (9 + (idx * 7) % 5), 2);
        rdatum := monat_ende + 3;

        dok := pg_temp.demo_dokument('RECHNUNG', rdatum, r.projekt, NULL, r.kunde, NULL, r.titel,
                  jsonb_build_array(
                      jsonb_build_object('t', 'Arbeitsstunden Werkstatt und Montage laut Stundennachweis',
                                         'b', 'Zuschnitt, Schweißen, Montage und Oberfläche.',
                                         'm', stunden, 'e', 'Std.', 'p', round(werkstatt_eur / stunden, 2)),
                      jsonb_build_object('t', 'Aufmaß, Planung und Bauleitung laut Stundennachweis',
                                         'b', 'Aufmaß vor Ort, Abstimmung mit der Hausverwaltung bzw. dem Bauhof.',
                                         'm', planung_h, 'e', 'Std.', 'p', coalesce(round(planung_eur / nullif(planung_h, 0), 2), 0)),
                      jsonb_build_object('t', 'Material laut Lieferscheinen',
                                         'b', 'Stahl, Verzinkung und Befestigungsmaterial.',
                                         'm', 1, 'e', 'psch.', 'p', round(material * 1.20, 2))),
                  p_bezahlt => true);
        UPDATE projekt p SET brutto_preis = d.betrag_brutto
        FROM ausgangs_geschaeftsdokument d WHERE d.id = dok AND p.id = r.projekt;

        -- Einkauf: Stahl (65 %) und Verzinkung bzw. Schrauben (35 %), Mitte des Monats, bezahlt
        FOR e IN SELECT * FROM (VALUES
                (lf_stahl, 'SB-' || (21000 + idx), 0.65, 'Flachstahl, Rohre und Bleche'),
                (CASE r.nr WHEN 1 THEN lf_zink ELSE lf_schrauben END,
                 CASE r.nr WHEN 1 THEN 'VZ-' || (7000 + idx) ELSE 'SM-' || (500 + idx) END, 0.35,
                 CASE r.nr WHEN 1 THEN 'Feuerverzinken und Pulverbeschichten' ELSE 'Schwerlastanker und Befestigungsmaterial' END))
                AS t(lieferant, nummer, anteil, inhalt) LOOP
            edatum := least(r.monat + 14, monat_ende);
            INSERT INTO lieferant_dokument (lieferant_id, typ, original_dateiname, gespeicherter_dateiname,
                                            upload_datum, ausgeblendet, version)
            VALUES (e.lieferant, 'RECHNUNG', 'Rechnung ' || e.nummer || '.pdf', 'demo-lf-' || e.nummer || '.pdf',
                    edatum + time '09:15', false, 0)
            RETURNING id INTO dok;
            INSERT INTO lieferant_geschaeftsdokument (id, dokument_nummer, dokument_datum, betrag_netto, betrag_brutto,
                                                      mwst_satz, zahlungsziel, bezahlt, bezahlt_am, bereits_gezahlt,
                                                      genehmigt, lagerbestellung, manuelle_pruefung_erforderlich,
                                                      verifiziert, mit_skonto, datenquelle, analysiert_am)
            VALUES (dok, e.nummer, edatum, round(material * e.anteil, 2), round(material * e.anteil * 1.19, 2),
                    0.1900, edatum + 14, true, edatum + 12, true, true, false, false, true, false, 'MANUELL',
                    edatum + time '09:20');
            INSERT INTO lieferant_dokument_projekt_anteil (dokument_id, projekt_id, absoluter_betrag, berechneter_betrag,
                                                           streckung_jahre, beschreibung, zugeordnet_am)
            VALUES (dok, r.projekt, round(material * e.anteil, 2), round(material * e.anteil, 2), 1, e.inhalt,
                    (edatum + 1) + time '10:00');
        END LOOP;
    END LOOP;

    RAISE NOTICE 'Geschäftsjahr geladen: % Regie-Aufträge mit Rechnung und Einkauf, % Zeitbuchungen, % Abwesenheitstage.',
        (SELECT count(*) FROM demo_regie), bloecke,
        (SELECT count(*) FROM abwesenheit WHERE datum BETWEEN start AND ende);
END $$;
