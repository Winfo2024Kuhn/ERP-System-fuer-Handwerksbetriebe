-- Mitarbeiter: Anmelde-Code der Handy-App nicht mehr im Klartext speichern.
--
-- WARUM
--   Bisher stand der persönliche Anmelde-Code (UUID) im Klartext in mitarbeiter.login_token. Wer
--   einen Datenbank-Dump in die Hände bekam, konnte sich damit als jeder Mitarbeiter anmelden.
--   Ab jetzt:
--     anmelde_code_hash            SHA-256 (64 Hex-Zeichen) über den klein geschriebenen Code.
--                                  Nur darüber wird bei der Anmeldung gesucht (eindeutig).
--     anmelde_code_verschluesselt  derselbe Code, verschlüsselt mit mail.credentials.encryption-key
--                                  (liegt außerhalb der Datenbank), damit das Büro ihn wieder
--                                  anzeigen kann. Füllt der Java-Lauf AnmeldeCodeUmstellung.
--     system_kennung               feste Kennung von System-Mitarbeitern (z. B. "__SYSTEM_FUNNEL__"
--                                  für "Webseite"). Kein Anmelde-Code, kein Geheimnis.
--
-- ABLAUF (zweistufig, ohne dass ein Handy neu angemeldet werden muss)
--   1. Diese Migration legt die Spalten an und füllt den Hash für alle vorhandenen UUID-Codes direkt
--      in SQL. Damit läuft die Anmeldung ab der ersten Sekunde nach dem Start über den Hash.
--      Hash = encode(sha256(convert_to(lower(code),'UTF8')),'hex') – genau wie AnmeldeCodeHash in Java.
--      Der Klartext bleibt hier noch stehen.
--   2. Beim Start schreibt AnmeldeCodeUmstellung (Java) die verschlüsselte Fassung und setzt
--      login_token danach auf NULL. Ohne Schlüssel wird der Klartext trotzdem gelöscht (Code gilt
--      weiter, lässt sich aber nicht mehr anzeigen).
--   Die Spalte login_token bleibt vorerst als leere Altspalte stehen; ein späteres Update entfernt sie.
--
-- IDEMPOTENT
--   ADD COLUMN IF NOT EXISTS, CREATE UNIQUE INDEX IF NOT EXISTS, Updates nur auf noch leere Felder.

ALTER TABLE mitarbeiter ADD COLUMN IF NOT EXISTS anmelde_code_hash VARCHAR(64);
ALTER TABLE mitarbeiter ADD COLUMN IF NOT EXISTS anmelde_code_verschluesselt VARCHAR(255);
ALTER TABLE mitarbeiter ADD COLUMN IF NOT EXISTS system_kennung VARCHAR(64);

CREATE UNIQUE INDEX IF NOT EXISTS ux_mitarbeiter_anmelde_code_hash ON mitarbeiter (anmelde_code_hash);
CREATE UNIQUE INDEX IF NOT EXISTS ux_mitarbeiter_system_kennung ON mitarbeiter (system_kennung);

-- System-Mitarbeiter: Kennung umziehen, login_token leeren (dort stand nie ein Anmelde-Code).
UPDATE mitarbeiter
   SET system_kennung = login_token
 WHERE art = 'SYSTEM'
   AND system_kennung IS NULL
   AND login_token IS NOT NULL;

UPDATE mitarbeiter
   SET login_token = NULL
 WHERE art = 'SYSTEM'
   AND system_kennung IS NOT NULL;

-- Menschen: Hash aus dem bisherigen Code (nur echte UUID-Codes; andere Werte konnten sich nie anmelden).
-- Zwei Codes, die sich nur in Groß-/Kleinschreibung unterscheiden, bekommen keinen Hash (Eindeutigkeit);
-- bei zufälligen UUIDs kommt das praktisch nicht vor.
UPDATE mitarbeiter m
   SET anmelde_code_hash = encode(sha256(convert_to(lower(m.login_token), 'UTF8')), 'hex')
 WHERE m.art IS DISTINCT FROM 'SYSTEM'
   AND m.anmelde_code_hash IS NULL
   AND m.login_token ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
   AND NOT EXISTS (
       SELECT 1 FROM mitarbeiter andere
        WHERE andere.id <> m.id
          AND (lower(andere.login_token) = lower(m.login_token)
               OR andere.anmelde_code_hash = encode(sha256(convert_to(lower(m.login_token), 'UTF8')), 'hex')));
