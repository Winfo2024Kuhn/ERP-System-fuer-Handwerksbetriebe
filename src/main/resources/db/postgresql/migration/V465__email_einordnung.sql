-- Spam-Einordnung 1/4 (Issue #385): ein Besitzer für die Ablage jeder Mail, nichts wird gelöscht.
--
-- WARUM
-- Bisher setzten viele Stellen is_spam/is_newsletter/spam_score/user_spam_verdict, und ein
-- nächtlicher Lauf löschte Spam, Newsletter und Papierkorb nach 30 Tagen endgültig – auch auf dem
-- Mailserver. Echte Mails gingen so verloren. Jetzt hat jede Mail genau eine Einordnung, die nur
-- der Einordnungs-Kern (service/einordnung/EinordnungService) ändert. Der Papierkorb ist die
-- Endstation, automatisch wird nichts gelöscht.
--
-- WAS
--   email.einordnung_kategorie      POSTEINGANG | NEWSLETTER | SPAM; NULL = noch nicht eingeordnet
--   email.einordnung_verdacht       NULL | SPAM (für Teil 2, heute immer leer)
--   email.einordnung_quelle         AUTOMATISCH | HAND | SCHUTZ (Schutz = von Hand zugeordnet/beantwortet)
--   email.einordnung_belege         Kürzel, warum (z. B. PUNKTE_92, ZUGEORDNET, ALTBESTAND)
--   email.eingeordnet_am            ändert sich nur, wenn die Kategorie wechselt
--   email.einordnung_regel_version  Version der Entscheidungsregel bei Automatik
--   spam_urteil                     ein Urteil je Mail: SPAM | KEIN_SPAM, Quelle HAND | STILL
-- Java-Enums, daher VARCHAR ohne CHECK.
--
-- ÜBERNAHME DER BESTANDSDATEN (Reihenfolge = Vorrang)
--   1. user_spam_verdict SPAM               → SPAM, HAND
--   2. user_spam_verdict HAM                → NEWSLETTER (wenn is_newsletter) sonst POSTEINGANG, HAND
--   3. zugeordnet (Projekt, Anfrage, Lieferant, Steuerberater) → POSTEINGANG, SCHUTZ
--      Bewusst auch automatisch zugeordnete Mails (laut Spec): Im Bestand ist nicht mehr zu
--      unterscheiden, wer zugeordnet hat. Zur Laufzeit schützen nur die Zuordnung von Hand und die
--      eigene Antwort (Quelle SCHUTZ); automatisch zugeordnete Mails werden dort trotzdem nie Spam.
--   4. alle übrigen behalten ihren Ordner  → SPAM (is_spam) / NEWSLETTER (is_newsletter) / POSTEINGANG, AUTOMATISCH
--   eingeordnet_am = COALESCE(processed_at, sent_at, now())
--   spam_urteil aus user_spam_verdict: SPAM/HAM → Quelle HAND, HAM_IMPLICIT → Quelle STILL.
-- Danach fallen is_newsletter, spam_score und bayes_score weg; der Index des Server-Spam-Abgleichs
-- (V443) zieht auf einordnung_kategorie um. is_spam wird geleert (gelöscht und leer, ohne NOT NULL,
-- neu angelegt), denn V443 legt bei jedem erneuten Lauf aller Migrationen einen Index darauf an und
-- bestehende Migrationen bleiben unverändert. Kein Code liest oder schreibt is_spam mehr.
-- user_spam_verdict bleibt als Spalte stehen, wird aber nicht mehr geschrieben.
--
-- ROBUSTHEIT
-- ADD COLUMN / CREATE ... IF NOT EXISTS, Übernahme nur, solange is_newsletter noch da ist (also nur im
-- ersten Lauf) und nur für Mails ohne Kategorie, Urteile mit ON CONFLICT DO NOTHING – ein zweiter Lauf
-- ändert nichts.

ALTER TABLE email ADD COLUMN IF NOT EXISTS einordnung_kategorie VARCHAR(20);
ALTER TABLE email ADD COLUMN IF NOT EXISTS einordnung_verdacht VARCHAR(20);
ALTER TABLE email ADD COLUMN IF NOT EXISTS einordnung_quelle VARCHAR(20);
ALTER TABLE email ADD COLUMN IF NOT EXISTS einordnung_belege TEXT;
ALTER TABLE email ADD COLUMN IF NOT EXISTS eingeordnet_am TIMESTAMP(6) WITHOUT TIME ZONE;
ALTER TABLE email ADD COLUMN IF NOT EXISTS einordnung_regel_version INTEGER;

CREATE TABLE IF NOT EXISTS spam_urteil (
    id          BIGSERIAL PRIMARY KEY,
    email_id    BIGINT NOT NULL UNIQUE REFERENCES email (id) ON DELETE CASCADE,
    urteil      VARCHAR(20) NOT NULL,
    quelle      VARCHAR(20) NOT NULL,
    erstellt_am TIMESTAMP(6) WITHOUT TIME ZONE NOT NULL
);

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = current_schema() AND table_name = 'email' AND column_name = 'is_newsletter') THEN

        -- 1. Spam-Urteil von Hand
        UPDATE email
        SET einordnung_kategorie = 'SPAM', einordnung_quelle = 'HAND', einordnung_belege = 'ALTBESTAND',
            eingeordnet_am = COALESCE(processed_at, sent_at, now())
        WHERE einordnung_kategorie IS NULL AND user_spam_verdict = 'SPAM';

        -- 2. „Kein Spam“ von Hand (Newsletter bleiben Newsletter)
        UPDATE email
        SET einordnung_kategorie = CASE WHEN is_newsletter THEN 'NEWSLETTER' ELSE 'POSTEINGANG' END,
            einordnung_quelle = 'HAND', einordnung_belege = 'ALTBESTAND',
            eingeordnet_am = COALESCE(processed_at, sent_at, now())
        WHERE einordnung_kategorie IS NULL AND user_spam_verdict = 'HAM';

        -- 3. Zugeordnete Mails sind geschützt
        UPDATE email
        SET einordnung_kategorie = 'POSTEINGANG', einordnung_quelle = 'SCHUTZ', einordnung_belege = 'ZUGEORDNET',
            eingeordnet_am = COALESCE(processed_at, sent_at, now())
        WHERE einordnung_kategorie IS NULL
          AND (projekt_id IS NOT NULL OR anfrage_id IS NOT NULL OR lieferant_id IS NOT NULL
               OR steuerberater_id IS NOT NULL);

        -- 4. Alle übrigen bleiben in ihrem Ordner
        UPDATE email
        SET einordnung_kategorie = CASE WHEN is_spam THEN 'SPAM'
                                        WHEN is_newsletter THEN 'NEWSLETTER'
                                        ELSE 'POSTEINGANG' END,
            einordnung_quelle = 'AUTOMATISCH',
            einordnung_belege = 'ALTBESTAND' || COALESCE(',PUNKTE_' || spam_score, ''),
            eingeordnet_am = COALESCE(processed_at, sent_at, now())
        WHERE einordnung_kategorie IS NULL;
    END IF;
END $$;

-- Urteile aus user_spam_verdict (die Spalte bleibt, daher auch im zweiten Lauf lesbar)
INSERT INTO spam_urteil (email_id, urteil, quelle, erstellt_am)
SELECT e.id,
       CASE WHEN e.user_spam_verdict = 'SPAM' THEN 'SPAM' ELSE 'KEIN_SPAM' END,
       CASE WHEN e.user_spam_verdict = 'HAM_IMPLICIT' THEN 'STILL' ELSE 'HAND' END,
       COALESCE(e.processed_at, e.sent_at, now())
FROM email e
WHERE e.user_spam_verdict IN ('SPAM', 'HAM', 'HAM_IMPLICIT')
ON CONFLICT (email_id) DO NOTHING;

-- Index des Server-Spam-Abgleichs (V443) auf die neue Spalte umziehen
DROP INDEX IF EXISTS idx_email_spam_offen;
CREATE INDEX IF NOT EXISTS idx_email_einordnung_spam_offen ON email (id)
    WHERE einordnung_kategorie = 'SPAM' AND deleted_at IS NULL;
-- Zähler der Glocke für ungelesene Newsletter (wie oben für Spam)
CREATE INDEX IF NOT EXISTS idx_email_einordnung_newsletter_offen ON email (id)
    WHERE einordnung_kategorie = 'NEWSLETTER' AND deleted_at IS NULL;
-- Nachlauf der Einordnung sucht Mails ohne Kategorie
CREATE INDEX IF NOT EXISTS idx_email_ohne_einordnung ON email (id) WHERE einordnung_kategorie IS NULL;

-- Alte Spalten entfernen (is_spam nur leeren, siehe Kopf; beides nur im ersten Lauf)
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = current_schema() AND table_name = 'email' AND column_name = 'is_newsletter') THEN
        ALTER TABLE email DROP COLUMN IF EXISTS is_spam;
        ALTER TABLE email ADD COLUMN is_spam BOOLEAN;
        COMMENT ON COLUMN email.is_spam IS 'Veraltet seit V465, immer leer. Bleibt nur, weil V443 einen Index darauf anlegt.';
        ALTER TABLE email DROP COLUMN is_newsletter;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = current_schema() AND table_name = 'email' AND column_name = 'spam_score') THEN
        ALTER TABLE email DROP COLUMN spam_score;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = current_schema() AND table_name = 'email' AND column_name = 'bayes_score') THEN
        ALTER TABLE email DROP COLUMN bayes_score;
    END IF;
END $$;
