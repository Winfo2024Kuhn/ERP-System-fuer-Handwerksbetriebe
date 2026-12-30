import { blattMasse } from './blatt';
import { neueVerbindungsId } from './karten';
import { besteSeiten, GEGENSEITE, linienNachziehen } from './linien';
import type { KartenSeite, OrganigrammInhalt, Verbindung } from './typen';

export interface VerbindungsWunsch {
  von: string;
  vonSeite: KartenSeite;
  nach: string;
  /** null, wenn auf die Karte statt auf einen Anfasspunkt losgelassen wurde. */
  nachSeite: KartenSeite | null;
}

export function mitLinien(inhalt: OrganigrammInhalt, bewegt?: ReadonlySet<string>): OrganigrammInhalt {
  const verbindungen = linienNachziehen(inhalt.karten, inhalt.verbindungen, blattMasse(inhalt.format, inhalt.ausrichtung).f, bewegt);
  return verbindungen === inhalt.verbindungen ? inhalt : { ...inhalt, verbindungen };
}

/** Nicht mit sich selbst und je Paar nur eine Linie. `ausser` ist die Linie, die gerade umgehängt wird. */
export function verbindungErlaubt(inhalt: OrganigrammInhalt, a: string, b: string, ausser?: string): boolean {
  if (a === b) return false;
  return !inhalt.verbindungen.some((v) => v.id !== ausser && ((v.von === a && v.nach === b) || (v.von === b && v.nach === a)));
}

/** Von wo nach wo: Wer von unten nach oben zieht, meint die obere Karte als Vorgesetzte. */
function ausgerichtet(inhalt: OrganigrammInhalt, wunsch: VerbindungsWunsch): Pick<Verbindung, 'von' | 'nach' | 'vonSeite' | 'nachSeite'> | null {
  const von = inhalt.karten.find((k) => k.id === wunsch.von);
  const nach = inhalt.karten.find((k) => k.id === wunsch.nach);
  if (!von || !nach) return null;
  const { vonSeite } = wunsch;
  const [passende, gegenueber] = besteSeiten(von, nach);
  const nachSeite = wunsch.nachSeite ?? (vonSeite === passende ? gegenueber : GEGENSEITE[passende]);
  const nachOben = (vonSeite === 'OBEN' && nachSeite !== 'OBEN') || (nachSeite === 'UNTEN' && vonSeite !== 'UNTEN');
  return nachOben
    ? { von: wunsch.nach, vonSeite: nachSeite, nach: wunsch.von, nachSeite: vonSeite }
    : { von: wunsch.von, vonSeite, nach: wunsch.nach, nachSeite };
}

export function verbinde(inhalt: OrganigrammInhalt, wunsch: VerbindungsWunsch): OrganigrammInhalt {
  const enden = verbindungErlaubt(inhalt, wunsch.von, wunsch.nach) ? ausgerichtet(inhalt, wunsch) : null;
  if (!enden) return inhalt;
  const neu: Verbindung = { id: neueVerbindungsId(inhalt.verbindungen), ...enden, linie: 'DURCHGEZOGEN', punkte: [] };
  return mitLinien({ ...inhalt, verbindungen: [...inhalt.verbindungen, neu] }, new Set());
}

/** Hängt ein Ende einer Linie um. Oben und unten bleiben, wie sie waren. */
export function haengeUm(inhalt: OrganigrammInhalt, id: string, enden: Pick<Verbindung, 'von' | 'nach' | 'vonSeite' | 'nachSeite'>): OrganigrammInhalt {
  const alt = inhalt.verbindungen.find((v) => v.id === id);
  if (!alt || !verbindungErlaubt(inhalt, enden.von, enden.nach, id)) return inhalt;
  const verbindungen = inhalt.verbindungen.map((v) => (v.id === id ? { ...v, ...enden, punkte: [] } : v));
  return mitLinien({ ...inhalt, verbindungen }, new Set([alt.von]));
}

export function aendereVerbindung(inhalt: OrganigrammInhalt, ids: readonly string[], aenderung: Pick<Verbindung, 'linie'>): OrganigrammInhalt {
  return { ...inhalt, verbindungen: inhalt.verbindungen.map((v) => (ids.includes(v.id) ? { ...v, ...aenderung } : v)) };
}

/** Tastaturweg zum Verbinden: „Steht unter“ in den Eigenschaften. */
export function setzeVorgesetzten(inhalt: OrganigrammInhalt, id: string, vorgesetzter: string | null): OrganigrammInhalt {
  const alte = inhalt.verbindungen.filter((v) => v.nach === id);
  const bisherige = new Set(alte.map((v) => v.von));
  const ohne = mitLinien({ ...inhalt, verbindungen: inhalt.verbindungen.filter((v) => v.nach !== id) }, bisherige);
  if (vorgesetzter === null) return ohne;
  if (!verbindungErlaubt(ohne, vorgesetzter, id)) return inhalt;
  const von = inhalt.karten.find((k) => k.id === vorgesetzter);
  const nach = inhalt.karten.find((k) => k.id === id);
  if (!von || !nach) return inhalt;
  // Hängen dort schon andere, läuft die neue Linie genauso wie deren Linien.
  const geschwister = ohne.verbindungen.find((v) => v.von === vorgesetzter);
  const [vonSeite, nachSeite] = geschwister ? [geschwister.vonSeite, geschwister.nachSeite] : besteSeiten(von, nach);
  const neu: Verbindung = { id: neueVerbindungsId(inhalt.verbindungen), von: vorgesetzter, nach: id, vonSeite, nachSeite, linie: 'DURCHGEZOGEN', punkte: [] };
  return mitLinien({ ...ohne, verbindungen: [...ohne.verbindungen, neu] }, new Set());
}
