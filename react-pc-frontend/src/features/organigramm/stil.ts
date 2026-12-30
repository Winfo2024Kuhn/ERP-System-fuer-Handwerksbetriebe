import type { Karte, KartenArt, KartenStil, OrganigrammInhalt } from './typen';

/** Die Farbe einer Karte ist immer gespeichert und wird nie aus Linien oder Platz abgeleitet. */

export type KartenGruppe = 'ABTEILUNGEN' | 'MITARBEITER';

export const GRUPPEN_NAME: Record<KartenGruppe, string> = { ABTEILUNGEN: 'Abteilungen', MITARBEITER: 'Mitarbeiter' };

/** Offene Stellen und freie Felder zählen zu den Mitarbeitern. */
export function gruppeVon({ art }: { art: KartenArt }): KartenGruppe {
  return art === 'ABTEILUNG' ? 'ABTEILUNGEN' : 'MITARBEITER';
}

export function kartenDerGruppe(karten: readonly Karte[], gruppe: KartenGruppe): Karte[] {
  return karten.filter((k) => gruppeVon(k) === gruppe);
}

/** Neue Karten sehen aus wie die meisten ihrer Gruppe, bei Gleichstand wie die zuletzt hinzugefügte. */
export function stilFuerNeue(karten: readonly Karte[], art: KartenArt): KartenStil {
  const gruppe = gruppeVon({ art });
  const anzahl = new Map<KartenStil, number>();
  let stil: KartenStil = gruppe === 'ABTEILUNGEN' ? 'KRAEFTIG' : 'SCHLICHT';
  // Von hinten gezählt: Der jüngste Stil steht zuerst in der Map und gewinnt den Gleichstand.
  for (const k of kartenDerGruppe(karten, gruppe).reverse()) anzahl.set(k.stil, (anzahl.get(k.stil) ?? 0) + 1);
  let meiste = 0;
  for (const [kandidat, n] of anzahl) if (n > meiste) [stil, meiste] = [kandidat, n];
  return stil;
}

/** Die Farbe, die alle haben; `null` bei gemischten Farben. */
export function gemeinsamerStil(karten: readonly Karte[]): KartenStil | null {
  return karten.length > 0 && karten.every((k) => k.stil === karten[0].stil) ? karten[0].stil : null;
}

/** Das Schloss gilt nur für den Platz, deshalb auch bei festgesetzten Karten. */
export function setzeStil(inhalt: OrganigrammInhalt, ids: readonly string[], stil: KartenStil): OrganigrammInhalt {
  const betroffen = new Set(inhalt.karten.filter((k) => ids.includes(k.id) && k.stil !== stil));
  if (betroffen.size === 0) return inhalt;
  return { ...inhalt, karten: inhalt.karten.map((k) => (betroffen.has(k) ? { ...k, stil } : k)) };
}

export function setzeStilDerGruppe(inhalt: OrganigrammInhalt, gruppe: KartenGruppe, stil: KartenStil): OrganigrammInhalt {
  return setzeStil(inhalt, kartenDerGruppe(inhalt.karten, gruppe).map((k) => k.id), stil);
}
