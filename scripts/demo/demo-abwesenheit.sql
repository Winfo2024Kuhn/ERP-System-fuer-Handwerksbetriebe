-- Demo: Abwesenheiten und eigene Urlaubsanträge (Teil nach demo-signaturen.sql, nur wenn Teil 1 in derselben
-- psql-Sitzung geladen hat). Tage relativ zu heute, jeweils ab einem Montag:
--   Max hat in gut drei Wochen Urlaub und seine Abwesenheit dafür schon geplant,
--   in gut zwei Monaten noch einmal genehmigten Urlaub ohne Abwesenheit. Dafür schlägt die Glocke sie vor.
--   Dazu ein Firmenurlaub für alle Postfächer in gut vier Monaten.
-- Es geht keine automatische Antwort raus: Die Demo ruft keine Mails ab (Mailpit hat kein IMAP). Das Postfach von
-- Max hat keinen Zugang, seine Mails gehen über das Standard-Konto an Mailpit. Die Texte sind die Vorschläge des
-- Programms, das prüft DemoAbwesenheitTest.

DO $$
DECLARE
    ma_max bigint; demo_benutzer bigint; postfach bigint; urlaub bigint; beginn date;
    montag CONSTANT date := date_trunc('week', CURRENT_DATE)::date;
BEGIN
    IF current_setting('demo.geladen', true) IS DISTINCT FROM 'ja' THEN
        RETURN;
    END IF;
    ma_max := pg_temp.demo_ma('Max');
    SELECT id INTO demo_benutzer FROM frontend_user_profile WHERE username = 'demo';

    INSERT INTO email_absender (email_adresse, anzeigename, aktiv, sortierung)
    VALUES ('max@mustermann-metallbau.test', 'Max Mustermann', true, 10) RETURNING id INTO postfach;
    UPDATE frontend_user_profile SET email_absender_id = postfach WHERE id = demo_benutzer;

    -- Max ist Geschäftsführer: Sein Urlaub ist sofort genehmigt, die Tage zählen ohne Stunden (wie im Programm).
    FOREACH beginn IN ARRAY ARRAY[montag + 28, montag + 70] LOOP
        INSERT INTO urlaubsantrag (mitarbeiter_id, von_datum, bis_datum, typ, status, bemerkung, entschieden_am)
        VALUES (ma_max, beginn, beginn + 11, 'URLAUB', 'GENEHMIGT', NULL, now()) RETURNING id INTO urlaub;
        INSERT INTO abwesenheit (mitarbeiter_id, urlaubsantrag_id, datum, stunden, typ, notiz)
        SELECT ma_max, urlaub, g::date, 0, 'URLAUB', 'URLAUB (GF-Eintrag)'
        FROM generate_series(beginn, beginn + 11, interval '1 day') AS g
        WHERE EXTRACT(ISODOW FROM g) <= 5 AND NOT EXISTS (SELECT 1 FROM feiertag f WHERE f.datum = g::date AND f.aktiv);
    END LOOP;

    INSERT INTO out_of_office_schedule (title, start_at, end_at, active, benutzer_id, alle_postfaecher,
                                        signatur_anhaengen, subject_template, body_template)
    VALUES ('Abwesenheit', montag + 28, montag + 39, true, demo_benutzer, false, true,
            'Automatische Antwort: {{subject}}',
            $persoenlich$<p>Guten Tag,</p><p>vielen Dank für Ihre Nachricht. Ich bin vom {{start}} bis {{ende}} nicht erreichbar. Danach melde ich mich so schnell wie möglich bei Ihnen.</p><p>Mit freundlichen Grüßen</p>$persoenlich$),
           ('Firmenurlaub', montag + 126, montag + 137, true, NULL, true, true,
            'Automatische Antwort: {{subject}}',
            $betrieb$<p>Guten Tag,</p><p>vielen Dank für Ihre Nachricht. Unser Betrieb ist vom {{start}} bis {{ende}} geschlossen. Danach melden wir uns so schnell wie möglich bei Ihnen.</p><p>Mit freundlichen Grüßen</p>$betrieb$);

    RAISE NOTICE 'Abwesenheiten angelegt: Urlaub von Max mit und ohne Abwesenheit, Firmenurlaub.';
END $$;
