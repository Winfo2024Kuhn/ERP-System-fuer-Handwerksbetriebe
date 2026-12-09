-- Demo: verschiebt alle Datums- und Zeitwerte um ganze Wochen nach vorn, damit ein
-- älterer Ausgangsstand wieder "von heute" ist (Anfrage von vor drei Tagen bleibt
-- von vor drei Tagen, offene Posten werden nicht immer älter). Ganze Wochen, damit
-- Arbeitstage Arbeitstage bleiben; die restlichen Tage bis gestern bucht danach
-- demo-zeiten-auffuellen.sql.
--
-- Aufruf nur durch scripts/demo/demo-zuruecksetzen.sh, direkt nach dem Zurückspielen:
--   psql -v tage=14 < demo-datum-verschieben.sql
-- Nur in einer Demo-Datenbank (Kennzeichen demo.instanz bzw. fester Demo-Anmelde-Code).
--
-- Unverändert bleiben: Feiertage (stehen fest im Kalender), die Flyway-Historie und
-- alle Audit-Tabellen samt Hash-Ketten (deren Prüfsummen enthalten die Zeitstempel).
-- Die zwischengespeicherten Monats-Salden werden gelöscht, das ERP rechnet sie neu.
-- Geschoben wird je Tabelle in zwei Schritten über einen weit entfernten Zeitraum:
-- PostgreSQL prüft eindeutige Spalten (z. B. ein Tag je Mitarbeiter) sofort je
-- Zeile, eine Verschiebung in einem Schritt könnte kurz mit einer Nachbarzeile kollidieren.

SELECT set_config('demo.tage', :'tage', false) AS tage \gset demo_

DO $$
DECLARE
    demo_code_hash CONSTANT text :=
        encode(sha256(convert_to('de300000-0000-4000-8000-000000000001', 'UTF8')), 'hex');
    tage int := current_setting('demo.tage')::int;
    umweg CONSTANT int := 400000;
    t record;
    hin text;
    zurueck text;
BEGIN
    -- Demo-Datenbank: Kennzeichen demo.instanz (seit es das gibt) oder, für ältere
    -- Ausgangsstände ohne Kennzeichen, der feste Demo-Anmelde-Code von Jonas Beispiel.
    -- Beides gibt es in keiner echten Installation.
    IF NOT EXISTS (SELECT 1 FROM system_setting WHERE setting_key = 'demo.instanz' AND setting_value = 'erp-demo')
       AND NOT EXISTS (SELECT 1 FROM mitarbeiter WHERE anmelde_code_hash = demo_code_hash) THEN
        RAISE EXCEPTION 'Keine Demo-Datenbank, Datumswerte bleiben unverändert.';
    END IF;
    IF tage <= 0 THEN
        RETURN;
    END IF;

    FOR t IN
        SELECT c.table_name,
               string_agg(format('%1$I = %1$I + make_interval(days => %%s)', c.column_name), ', ') AS zuweisung
        FROM information_schema.columns c
        JOIN information_schema.tables tb
          ON tb.table_schema = c.table_schema AND tb.table_name = c.table_name AND tb.table_type = 'BASE TABLE'
        WHERE c.table_schema = 'public'
          AND c.data_type IN ('date', 'timestamp without time zone', 'timestamp with time zone')
          AND c.is_generated = 'NEVER'
          AND c.table_name NOT IN ('flyway_schema_history', 'feiertag', 'monats_saldo')
          AND c.table_name NOT LIKE '%audit%'
          AND c.table_name NOT LIKE '%chain%'
        GROUP BY c.table_name
    LOOP
        hin := replace(t.zuweisung, '%s', (tage + umweg)::text);
        zurueck := replace(t.zuweisung, '%s', (-umweg)::text);
        EXECUTE format('UPDATE %I SET %s', t.table_name, hin);
        EXECUTE format('UPDATE %I SET %s', t.table_name, zurueck);
    END LOOP;

    UPDATE system_setting
       SET setting_value = to_char(setting_value::date + tage, 'YYYY-MM-DD')
     WHERE setting_key = 'zeiterfassung.eingefuehrt-am' AND setting_value ~ '^\d{4}-\d{2}-\d{2}$';
    DELETE FROM monats_saldo;
    -- Bearbeiten-Sperren aus der Zeit vor dem Speichern gelten nicht mehr
    DELETE FROM datensatz_lock;

    RAISE NOTICE 'Datumswerte um % Tage verschoben.', tage;
END $$;
