-- Schon gebuchte Krankheitstage der Phase ihrer langen Krankheit zuordnen (einmalige Nachholung).
--
-- Warum: Bisher bekam ein Krankheitstag seine Phase nur beim Speichern der Krankmeldung. Danach oder fuer
-- die Zukunft gebuchte Tage blieben ohne Phase und zaehlten in Monatsabschluss und DATEV als normale
-- Krankheit statt als Krankengeld oder Wiedereingliederung. Neue Tage ordnet jetzt KrankheitstagZuordnung zu.
--
-- Was passiert: Ein Tag vom Typ KRANKHEIT ohne Phase bekommt Meldung und Phase, wenn sein Datum in eine Phase
-- einer nicht zurueckgenommenen Meldung desselben Mitarbeiters faellt. bis_datum leer = offen, bei einer
-- beendeten Meldung zaehlt hoechstens der letzte Krankheitstag (ende).
--
-- Was sich NICHT aendert: vorhandene Zuordnungen, Stunden und gespeicherte Monatsabschluesse (monats_saldo).
--
-- Idempotent: Es werden nur Tage ohne Phase gewaehlt, ein zweiter Lauf trifft nichts mehr.
UPDATE abwesenheit a
SET langzeitkrankmeldung_id = treffer.meldung_id,
    langzeitkrankmeldung_phase_id = treffer.phase_id
FROM (
    SELECT DISTINCT ON (tag.id) tag.id AS tag_id, m.id AS meldung_id, p.id AS phase_id
    FROM abwesenheit tag
    JOIN langzeitkrankmeldung m ON m.mitarbeiter_id = tag.mitarbeiter_id
    JOIN langzeitkrankmeldung_phase p ON p.langzeitkrankmeldung_id = m.id
    WHERE tag.typ = 'KRANKHEIT'
      AND tag.langzeitkrankmeldung_phase_id IS NULL
      -- Haengt der Tag schon an einer Meldung (Phase wurde geloescht), kommt nur diese infrage.
      AND (tag.langzeitkrankmeldung_id IS NULL OR tag.langzeitkrankmeldung_id = m.id)
      AND m.status <> 'ABGEBROCHEN'
      AND tag.datum >= p.von_datum
      AND (p.bis_datum IS NULL OR tag.datum <= p.bis_datum)
      AND (m.ende IS NULL OR tag.datum <= m.ende)
    ORDER BY tag.id, p.von_datum, p.id
) treffer
WHERE a.id = treffer.tag_id;
