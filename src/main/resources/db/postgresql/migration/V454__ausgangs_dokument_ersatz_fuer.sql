-- „Neue Rechnung aus Storno“ (POST /api/ausgangs-dokumente/{id}/neu-aus-storno, StornoNeuauflageService).
--
-- WARUM
--   Nach dem Storno einer Rechnung (z. B. wegen eines Tippfehlers) legt ein Klick einen bearbeitbaren
--   Entwurf mit denselben Inhalten an. Beide Rechnungen zeigen danach, welche die andere ersetzt
--   („Ersatz für RE-…“ / „Ersetzt durch RE-…“).
--
-- WAS
--   ausgangs_geschaeftsdokument.ersatz_fuer_id   am neuen Entwurf: die stornierte Rechnung, die er
--                                                ersetzt. Leer bei allen anderen Dokumenten.
--   Eindeutiger Index: je stornierter Rechnung höchstens ein Ersatz (auch bei einem Doppelklick).
--   Die Dokumentkette (vorgaenger_id) bleibt davon unberührt: Der Ersatz hängt am Vorgänger der
--   stornierten Rechnung (AB/Angebot) bzw. ohne Vorgänger, wenn sie selbst keinen hatte.
--
-- LÖSCHEN
--   Wird der Ersatz-Entwurf gelöscht, verschwindet seine Zeile und der Platz ist wieder frei.
--   ON DELETE SET NULL nur zur Sicherheit: Stornierte Rechnungen werden nie gelöscht (GoBD).
--
-- ALTBESTAND
--   Keine Daten nachzutragen: Frühere Neuanlagen nach einem Storno sind nicht als Ersatz erkennbar.
--
-- ROBUSTHEIT
--   ADD COLUMN IF NOT EXISTS (der Fremdschlüssel steht in derselben Anweisung) und
--   CREATE UNIQUE INDEX IF NOT EXISTS – ein zweiter Lauf ändert nichts.

ALTER TABLE ausgangs_geschaeftsdokument
    ADD COLUMN IF NOT EXISTS ersatz_fuer_id BIGINT
        CONSTRAINT fk_ausgangs_geschaeftsdokument_ersatz_fuer
        REFERENCES ausgangs_geschaeftsdokument (id) ON DELETE SET NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_ausgangs_geschaeftsdokument_ersatz_fuer
    ON ausgangs_geschaeftsdokument (ersatz_fuer_id);
