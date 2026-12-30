import type { Baustein } from './karten';
import type { OrganigrammAenderungen, OrganigrammBausteine, OrganigrammInhalt } from './typen';

export interface BausteinEintrag {
  schluessel: string;
  name: string;
  zusatz: string | null;
  verwendet: boolean;
  neu: boolean;
  baustein: Baustein;
}

export interface BausteinAbschnitt {
  titel: 'Mitarbeiter' | 'Abteilungen' | 'Offene Stelle' | 'Freies Feld';
  eintraege: BausteinEintrag[];
}

const passt = (suche: string, ...texte: (string | null)[]) => {
  const klein = suche.trim().toLocaleLowerCase('de');
  return !klein || texte.some((t) => t?.toLocaleLowerCase('de').includes(klein));
};

const OFFENE_STELLE: BausteinEintrag = { schluessel: 'p-neu', name: 'Offene Stelle', zusatz: 'Rolle selbst eintragen', verwendet: false, neu: false, baustein: { art: 'POSITION', position: null } };
const FREIES_FELD: BausteinEintrag = { schluessel: 'frei', name: 'Freies Feld', zusatz: 'Zum Beispiel Steuerberater', verwendet: false, neu: false, baustein: { art: 'FREI', titel: 'Freies Feld' } };

const positionsEintraege = (bausteine: OrganigrammBausteine): BausteinEintrag[] => bausteine.positionen.map((p) => ({
  schluessel: `p-${p.id}`, name: p.name, zusatz: 'Position offen', verwendet: false, neu: false, baustein: { art: 'POSITION', position: p },
}));

/**
 * Die Liste links: oben die beiden kurzen Abschnitte, dann Mitarbeiter und Abteilungen, Neuzugänge zuerst.
 * Einzelne Positionen erscheinen erst bei der Suche; Abschnitte ohne Treffer bleiben dann weg.
 */
export function bausteinListe(
  bausteine: OrganigrammBausteine, inhalt: Pick<OrganigrammInhalt, 'karten'>, aenderungen: OrganigrammAenderungen | null, suche: string,
): BausteinAbschnitt[] {
  const leute = new Set(inhalt.karten.map((k) => k.mitarbeiterId));
  const abteilungen = new Set(inhalt.karten.map((k) => k.abteilungId));
  const neueLeute = new Set(aenderungen?.neueMitarbeiter.map((m) => m.id));
  const neueAbteilungen = new Set(aenderungen?.neueAbteilungen.map((a) => a.id));
  const neuZuerst = (a: BausteinEintrag, b: BausteinEintrag) => Number(b.neu) - Number(a.neu);

  const sucht = suche.trim() !== '';
  const abschnitte: BausteinAbschnitt[] = [
    { titel: 'Offene Stelle', eintraege: [OFFENE_STELLE, ...(sucht ? positionsEintraege(bausteine) : [])].filter((e) => passt(suche, e.name)) },
    { titel: 'Freies Feld', eintraege: [FREIES_FELD].filter((e) => passt(suche, e.name)) },
    {
      titel: 'Mitarbeiter',
      eintraege: bausteine.mitarbeiter
        .filter((m) => passt(suche, m.name, m.positionName, ...m.abteilungen.map((a) => a.name)))
        .map((m) => ({
          schluessel: `m-${m.id}`, name: m.name, zusatz: m.positionName ?? (m.abteilungen.map((a) => a.name).join(', ') || null),
          verwendet: leute.has(m.id), neu: neueLeute.has(m.id) && !leute.has(m.id), baustein: { art: 'MITARBEITER' as const, mitarbeiter: m },
        }))
        .sort(neuZuerst),
    },
    {
      titel: 'Abteilungen',
      eintraege: bausteine.abteilungen
        .filter((a) => passt(suche, a.name))
        .map((a) => ({
          schluessel: `a-${a.id}`, name: a.name, zusatz: null, verwendet: abteilungen.has(a.id),
          neu: neueAbteilungen.has(a.id) && !abteilungen.has(a.id), baustein: { art: 'ABTEILUNG' as const, abteilung: a },
        }))
        .sort(neuZuerst),
    },
  ];
  return abschnitte.filter((a) => !sucht || a.eintraege.length > 0);
}

/** Der gezogene Baustein zu seinem Schlüssel, auch eine Position aus der Suche. */
export function findeBaustein(bausteine: OrganigrammBausteine, schluessel: string): BausteinEintrag | undefined {
  return [...bausteinListe(bausteine, { karten: [] }, null, '').flatMap((a) => a.eintraege), ...positionsEintraege(bausteine)].find((e) => e.schluessel === schluessel);
}

const anzahl = (n: number, eins: string, viele: string) => `${n} ${n === 1 ? eins : viele}`;

/** Kurze Aufzählung für den Hinweisstreifen; null, wenn nichts anliegt. */
export function hinweisText(aenderungen: OrganigrammAenderungen): string | null {
  const { neueMitarbeiter, ausgeschieden, neueAbteilungen, entfallen } = aenderungen;
  const teile = [
    neueMitarbeiter.length ? anzahl(neueMitarbeiter.length, 'neuer Mitarbeiter', 'neue Mitarbeiter') : null,
    neueAbteilungen.length ? anzahl(neueAbteilungen.length, 'neue Abteilung', 'neue Abteilungen') : null,
    ausgeschieden ? anzahl(ausgeschieden, 'Stelle unbesetzt', 'Stellen unbesetzt') : null,
    entfallen ? anzahl(entfallen, 'Karte ohne Abteilung oder Position', 'Karten ohne Abteilung oder Position') : null,
  ].filter(Boolean);
  return teile.length ? `Seit dem letzten Speichern: ${teile.join(', ')}` : null;
}

/** Karten, deren Mitarbeiter weg ist oder deren Abteilung bzw. Position es nicht mehr gibt. */
export function betroffeneKarten(inhalt: Pick<OrganigrammInhalt, 'karten'>): string[] {
  return inhalt.karten.filter((k) => k.stammFehlt || (k.offen && k.art === 'MITARBEITER')).map((k) => k.id);
}

/** Neuzugänge, die noch nicht auf dem Blatt stehen. */
export function neuzugaenge(aenderungen: OrganigrammAenderungen, inhalt: Pick<OrganigrammInhalt, 'karten'>): OrganigrammAenderungen {
  return {
    ...aenderungen,
    neueMitarbeiter: aenderungen.neueMitarbeiter.filter((m) => !inhalt.karten.some((k) => k.mitarbeiterId === m.id)),
    neueAbteilungen: aenderungen.neueAbteilungen.filter((a) => !inhalt.karten.some((k) => k.abteilungId === a.id)),
  };
}
