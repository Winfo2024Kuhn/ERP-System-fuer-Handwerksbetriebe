-- Abwesenheit je Benutzer und Firmenurlaub fuer alle Postfaecher.
--
-- WARUM
--   Bisher hing eine Abwesenheitsnotiz nur an Postfaechern. Jetzt stellt jeder Benutzer seine eigene
--   Abwesenheit ein; sie gilt immer fuer das Postfach, das ihm gerade zugeordnet ist. Daneben gibt es
--   Notizen des Betriebs: fuer alle Postfaecher (Firmenurlaub) oder fuer gewaehlte allgemeine (info@).
--
-- WAS
--   out_of_office_schedule.benutzer_id        gesetzt = persoenliche Notiz dieses Benutzers, dann ohne
--                                             Zeilen in out_of_office_schedule_postfach. NULL = Betrieb.
--                                             Verschwindet mit dem Benutzer (ON DELETE CASCADE).
--   out_of_office_schedule.alle_postfaecher   TRUE = Notiz des Betriebs fuer jedes Postfach.
--   out_of_office_schedule.signatur_anhaengen TRUE = beim Senden die aktuelle Signatur anhaengen.
--
-- ALTBESTAND
--   Eine Notiz fuer genau EIN Postfach, das genau EINEM Benutzer gehoert, wird seine persoenliche.
--   Alles andere (auch max@ + info@) bleibt unveraendert beim Betrieb. Ist der Benutzer ausgeschaltet,
--   bleibt die Notiz ebenfalls beim Betrieb: Persoenliche Notizen wirken nur fuer aktive Benutzer, sie
--   wuerde sonst nicht mehr antworten und waere nirgends zu sehen.
--   Die feste Signatur (signature_id) bleibt und wird weiter angehaengt. Ohne signature_id steht die
--   Signatur oft schon im Text, darum signatur_anhaengen = FALSE.
--
-- ROBUSTHEIT
--   Zugeordnet wird nur, wenn benutzer_id gerade erst entsteht. Ein zweiter Lauf macht aus Notizen des
--   Betriebs also keine persoenlichen. Der letzte Schritt laeuft immer: V413 traegt bei einem zweiten
--   Lauf Postfaecher an Notizen ohne Postfach ein, bei diesen beiden Arten gehoeren dort keine hin.

DO $$
DECLARE
    erster_lauf BOOLEAN;
BEGIN
    erster_lauf := NOT EXISTS (
        SELECT 1 FROM pg_attribute
         WHERE attrelid = 'out_of_office_schedule'::regclass AND attname = 'benutzer_id' AND NOT attisdropped);

    ALTER TABLE out_of_office_schedule ADD COLUMN IF NOT EXISTS benutzer_id BIGINT;
    ALTER TABLE out_of_office_schedule ADD COLUMN IF NOT EXISTS alle_postfaecher BOOLEAN NOT NULL DEFAULT FALSE;
    ALTER TABLE out_of_office_schedule ADD COLUMN IF NOT EXISTS signatur_anhaengen BOOLEAN NOT NULL DEFAULT FALSE;

    IF erster_lauf THEN
        UPDATE out_of_office_schedule s
           SET benutzer_id = besitzer.id
          FROM (SELECT z.schedule_id, MIN(z.postfach_id) AS postfach_id
                  FROM out_of_office_schedule_postfach z
                 GROUP BY z.schedule_id
                HAVING COUNT(*) = 1) einzeln
          JOIN (SELECT u.email_absender_id, MIN(u.id) AS id
                  FROM frontend_user_profile u
                 WHERE u.email_absender_id IS NOT NULL
                 GROUP BY u.email_absender_id
                HAVING COUNT(*) = 1 AND BOOL_AND(u.active)) besitzer
            ON besitzer.email_absender_id = einzeln.postfach_id
         WHERE einzeln.schedule_id = s.id;
    END IF;
END $$;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_out_of_office_schedule_benutzer') THEN
        ALTER TABLE out_of_office_schedule
            ADD CONSTRAINT fk_out_of_office_schedule_benutzer FOREIGN KEY (benutzer_id)
            REFERENCES frontend_user_profile (id) ON DELETE CASCADE;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_out_of_office_schedule_benutzer ON out_of_office_schedule (benutzer_id);

DELETE FROM out_of_office_schedule_postfach z
 USING out_of_office_schedule s
 WHERE s.id = z.schedule_id
   AND (s.benutzer_id IS NOT NULL OR s.alle_postfaecher);
