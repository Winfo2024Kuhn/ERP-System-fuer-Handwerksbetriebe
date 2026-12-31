-- Zahlstand am Beleg, wenn er kein eigenes Lieferanten-Dokument hat (Issue #597, docs/KASSE_BUCHHALTUNG.md).
--
-- WARUM
-- Wiederholt ein Scan nur eine Rechnung, die es beim Lieferanten schon gibt, entsteht kein eigenes Dokument. Was im
-- Pruef-Fenster gewaehlt wurde ("bezahlt am ..."), stand dann nirgends. Jedes spaetere Speichern sah wie eine neue
-- Zahlung aus und bezahlte eine von Hand wieder geoeffnete Rechnung erneut.
--
-- WAS
--   beleg
--     bezahlt               Wahl aus dem Pruef-Fenster; NULL = nichts gewaehlt oder eigenes Dokument vorhanden
--     bezahlt_am            Zahldatum dazu
--     bezahlt_dokument_id   vorhandenes Dokument, das zuletzt durch diesen Beleg als bezahlt galt. Nur ein Merker,
--                           deshalb ohne Fremdschluessel: Er darf das Loeschen des Dokuments nicht aufhalten
--
-- Alte Belege bleiben NULL: Was damals gewaehlt wurde, ist nicht bekannt und wird nicht geraten.

ALTER TABLE beleg ADD COLUMN IF NOT EXISTS bezahlt BOOLEAN;
ALTER TABLE beleg ADD COLUMN IF NOT EXISTS bezahlt_am DATE;
ALTER TABLE beleg ADD COLUMN IF NOT EXISTS bezahlt_dokument_id BIGINT;
