import { useCallback, useMemo, useState } from 'react';
import {
  feldAenderungen, istLeer, leererVerlauf, rueckgaengig, schrittAufnehmen, tiefGleich, wiederholen, type Verlauf,
} from '../../lib/aenderungsVerlauf';
import { zumSpeichern } from './karten';
import type { OrganigrammInhalt } from './typen';

const SCHRITTE = 100;

interface Zustand {
  inhalt: OrganigrammInhalt;
  gespeichert: OrganigrammInhalt | null;
  verlauf: Verlauf<OrganigrammInhalt, never>;
}

export type Aenderung = OrganigrammInhalt | ((inhalt: OrganigrammInhalt) => OrganigrammInhalt);

/** Inhalt des Editors mit Rückgängig, Wiederholen und „ungespeichert“. `gespeichert` null = noch nie gespeichert. */
export function useEditorVerlauf(start: OrganigrammInhalt, gespeicherterStand: OrganigrammInhalt | null) {
  const [zustand, setZustand] = useState<Zustand>(() => ({ inhalt: start, gespeichert: gespeicherterStand, verlauf: leererVerlauf() }));

  /** `buendel`: gleiche Schlüssel kurz hintereinander zählen als ein Schritt (Pfeiltasten, Tippen). */
  const aendere = useCallback((bezeichnung: string, aenderung: Aenderung, buendel?: string) => {
    const jetzt = Date.now();
    setZustand((z) => {
      const inhalt = typeof aenderung === 'function' ? aenderung(z.inhalt) : aenderung;
      if (inhalt === z.inhalt) return z;
      const aenderungen = feldAenderungen<OrganigrammInhalt>(z.inhalt, inhalt);
      if (istLeer(aenderungen)) return z;
      return { ...z, inhalt, verlauf: schrittAufnehmen(z.verlauf, { bezeichnung, aenderungen, buendelSchluessel: buendel }, jetzt, SCHRITTE) };
    });
  }, []);

  const springe = useCallback((sprung: typeof rueckgaengig) => {
    setZustand((z) => {
      const ergebnis = sprung(z.verlauf);
      return ergebnis ? { ...z, inhalt: { ...z.inhalt, ...ergebnis.werte }, verlauf: ergebnis.verlauf } : z;
    });
  }, []);

  /** Nach dem Speichern: `gesendet` war der Stand beim Klick, `vomServer` hat die aktuellen Namen. */
  const gespeichert = useCallback((gesendet: OrganigrammInhalt, vomServer: OrganigrammInhalt) => {
    setZustand((z) => ({ ...z, gespeichert: vomServer, inhalt: z.inhalt === gesendet ? vomServer : z.inhalt }));
  }, []);

  /** Alles durch einen anderen Stand ersetzen (neu geladen, wiederhergestellt); der Verlauf beginnt neu. */
  const ersetze = useCallback((inhalt: OrganigrammInhalt, stand: OrganigrammInhalt | null) => {
    setZustand({ inhalt, gespeichert: stand, verlauf: leererVerlauf() });
  }, []);

  const { inhalt, verlauf } = zustand;
  // Nur was gespeichert wird, zählt: Neue Namen aus den Stammdaten sind keine eigene Änderung.
  const zuletzt = useMemo(() => zustand.gespeichert && zumSpeichern(zustand.gespeichert), [zustand.gespeichert]);
  const ungespeichert = useMemo(() => !tiefGleich(zumSpeichern(zustand.inhalt), zuletzt), [zustand.inhalt, zuletzt]);

  return {
    inhalt,
    ungespeichert,
    aendere,
    rueckgaengig: useCallback(() => springe(rueckgaengig), [springe]),
    wiederhole: useCallback(() => springe(wiederholen), [springe]),
    rueckgaengigText: verlauf.schritte[verlauf.schritte.length - 1]?.bezeichnung ?? null,
    wiederholenText: verlauf.wiederholbar[verlauf.wiederholbar.length - 1]?.bezeichnung ?? null,
    gespeichert,
    ersetze,
  };
}

export type EditorVerlauf = ReturnType<typeof useEditorVerlauf>;
