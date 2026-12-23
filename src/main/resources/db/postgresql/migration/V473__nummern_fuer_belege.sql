-- Nummern für Belege: Aufbau von Auftrags-, Dokument- und Anfragenummern selbst festlegen (Issue #519).
--
-- WARUM
-- Bisher stand das Format fest im Programm (Dokumente „RE-2026/12/00043“, Aufträge „2026/12/09600“).
-- Künftig legt jeder Betrieb Aufbau, Text davor/dahinter und Zählweise selbst fest.
--
-- WICHTIG: Durch diese Migration ändert sich KEINE Nummernfolge. Die ausgelieferten Regeln entsprechen
-- genau dem bisherigen Verhalten, und die Monatszähler der Dokumente laufen nahtlos weiter.
--
-- WAS
--   nummern_regel             eine Zeile je Nummernkreis (AUFTRAG, DOKUMENT, ANFRAGE)
--   nummern_dokument_praefix  Text vor der Nummer je Dokumenttyp („RE-“, „AG-“ …)
--   nummern_zaehler           laufende Zahl je Zeitraum („“, „2026“, „2026/12“) und Kunde (0 = ganzer Betrieb)
--                             naechste            Zahl, die als nächste versucht wird
--                             hoechste_vergebene  wirklich vergeben, NULL = noch keine
--   nummern_kundenzahl        „Kunde im Jahr“: der wievielte Kunde des Jahres jemand ist
--   nummern_protokoll         wer wann welche Regel geändert hat; das Programm hängt nur an (GoBD)
--   ausgangs_geschaeftsdokument_counter  entfällt, Stände nach nummern_zaehler übernommen
--   dokument_nummer           20 → 80 Zeichen (Dokument und Prüfprotokoll). Reine Verbreiterung: Inhalte und
--                             Prüfsummen (entry_hash) des Protokolls bleiben unverändert.
--   ausgangs_geschaeftsdokument.nummer_basis  Zahl, die Folgedokumente übernehmen (NULL = keine)
--   anfrage.anfragenummer     eigene Nummer der Anfrage; bestehende Anfragen bleiben ohne
--   Index auf dokument_nummer im Prüfprotokoll: Vor jeder Vergabe wird dort nachgesehen, damit die Nummer
--   eines gelöschten Entwurfs nie wiederkommt.
--
-- Auswahlwerte sind VARCHAR ohne CHECK, neue Werte brauchen keine Migration.
--
-- ROBUSTHEIT
-- IF NOT EXISTS, ON CONFLICT DO NOTHING und to_regclass; ein zweiter Lauf ändert nichts.

CREATE TABLE IF NOT EXISTS nummern_regel (
    bereich                     VARCHAR(20) PRIMARY KEY,
    format                      VARCHAR(20) NOT NULL,
    muster                      VARCHAR(40) NOT NULL,
    praefix                     VARCHAR(10) NOT NULL DEFAULT '',
    suffix                      VARCHAR(10) NOT NULL DEFAULT '',
    zaehlt_neu                  VARCHAR(20) NOT NULL,
    zaehlt_je                   VARCHAR(20) NOT NULL,
    erste_zahl                  INTEGER     NOT NULL DEFAULT 1,
    folgedokumente_uebernehmen  BOOLEAN     NOT NULL DEFAULT FALSE,
    version                     BIGINT      NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS nummern_dokument_praefix (
    bereich  VARCHAR(20) NOT NULL REFERENCES nummern_regel (bereich) ON DELETE CASCADE,
    typ      VARCHAR(30) NOT NULL,
    praefix  VARCHAR(10) NOT NULL,
    PRIMARY KEY (bereich, typ)
);

CREATE TABLE IF NOT EXISTS nummern_zaehler (
    id                  BIGSERIAL   PRIMARY KEY,
    bereich             VARCHAR(20) NOT NULL,
    zeitraum            VARCHAR(10) NOT NULL,
    kunde_id            BIGINT      NOT NULL DEFAULT 0,
    naechste            BIGINT      NOT NULL,
    hoechste_vergebene  BIGINT,
    CONSTRAINT uk_nummern_zaehler UNIQUE (bereich, zeitraum, kunde_id)
);

CREATE TABLE IF NOT EXISTS nummern_kundenzahl (
    id        BIGSERIAL   PRIMARY KEY,
    bereich   VARCHAR(20) NOT NULL,
    jahr      INTEGER     NOT NULL,
    kunde_id  BIGINT      NOT NULL,
    zahl      BIGINT      NOT NULL,
    CONSTRAINT uk_nummern_kundenzahl UNIQUE (bereich, jahr, kunde_id)
);

CREATE TABLE IF NOT EXISTS nummern_protokoll (
    id            BIGSERIAL    PRIMARY KEY,
    zeitpunkt     TIMESTAMP    NOT NULL,
    benutzer      VARCHAR(200) NOT NULL,
    bereich       VARCHAR(20)  NOT NULL,
    beschreibung  TEXT         NOT NULL
);

-- Ausgelieferte Regeln = bisheriges Verhalten (dieselben Werte wie NummernRegelWerte.auslieferung)
INSERT INTO nummern_regel (bereich, format, muster, praefix, zaehlt_neu, zaehlt_je, erste_zahl) VALUES
    ('AUFTRAG',  'STANDARD', '{JJJJ}/{MM}/{KJ:3}{NR:2}', '',    'JAHR',  'KUNDE',   0),
    ('DOKUMENT', 'MUSTER',   '{JJJJ}/{MM}/{NR:5}',       '',    'MONAT', 'BETRIEB', 1),
    ('ANFRAGE',  'STANDARD', '{JJJJ}-{NR:4}',            'AN-', 'JAHR',  'BETRIEB', 1)
ON CONFLICT (bereich) DO NOTHING;

INSERT INTO nummern_dokument_praefix (bereich, typ, praefix) VALUES
    ('DOKUMENT', 'ANGEBOT',              'AG-'),
    ('DOKUMENT', 'NACHTRAGSANGEBOT',     'NA-'),
    ('DOKUMENT', 'AUFTRAGSBESTAETIGUNG', 'AB-'),
    ('DOKUMENT', 'RECHNUNG',             'RE-'),
    ('DOKUMENT', 'TEILRECHNUNG',         'TR-'),
    ('DOKUMENT', 'ABSCHLAGSRECHNUNG',    'AR-'),
    ('DOKUMENT', 'SCHLUSSRECHNUNG',      'SR-'),
    ('DOKUMENT', 'GUTSCHRIFT',           'GU-'),
    ('DOKUMENT', 'STORNO',               'ST-')
ON CONFLICT (bereich, typ) DO NOTHING;

-- Monatszähler übernehmen: Stand 42 heißt „42 vergeben, 43 kommt als nächste“
DO $$
BEGIN
    IF to_regclass('ausgangs_geschaeftsdokument_counter') IS NOT NULL THEN
        INSERT INTO nummern_zaehler (bereich, zeitraum, kunde_id, naechste, hoechste_vergebene)
        SELECT 'DOKUMENT', monat_key, 0, zaehler + 1, NULLIF(zaehler, 0)
        FROM ausgangs_geschaeftsdokument_counter
        ON CONFLICT (bereich, zeitraum, kunde_id) DO NOTHING;
    END IF;
END $$;

DROP TABLE IF EXISTS ausgangs_geschaeftsdokument_counter;

ALTER TABLE ausgangs_geschaeftsdokument ALTER COLUMN dokument_nummer TYPE VARCHAR(80);
ALTER TABLE ausgangs_geschaeftsdokument_audit ALTER COLUMN dokument_nummer TYPE VARCHAR(80);

ALTER TABLE ausgangs_geschaeftsdokument ADD COLUMN IF NOT EXISTS nummer_basis VARCHAR(60);
CREATE INDEX IF NOT EXISTS idx_ausgangs_gd_nummer_basis ON ausgangs_geschaeftsdokument (nummer_basis);
CREATE INDEX IF NOT EXISTS idx_ausgangs_gd_audit_dokument_nummer ON ausgangs_geschaeftsdokument_audit (dokument_nummer);

ALTER TABLE anfrage ADD COLUMN IF NOT EXISTS anfragenummer VARCHAR(60);
CREATE UNIQUE INDEX IF NOT EXISTS uk_anfrage_anfragenummer ON anfrage (anfragenummer);
