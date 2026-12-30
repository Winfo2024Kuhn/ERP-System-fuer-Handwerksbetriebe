import type {
  BausteinMitarbeiter, Karte, KarteGespeichert, KartenStil, NameMitId, OrganigrammBausteine, OrganigrammInhalt, Rechteck,
} from './typen';

export const POSITION_OFFEN = 'Position offen';
/** Eine offene Stelle braucht laut Vertrag immer eine Position oder eine Rolle. */
export const NEUE_STELLE = 'Neue Stelle';
export const TEXT_MAX = 100;
/** Grenzen laut Vertrag. */
export const MAX_KARTEN = 500;
export const MAX_LINIEN = 1000;
export const ZU_VIELE_LINIEN = `Auf ein Blatt passen höchstens ${MAX_LINIEN} Linien.`;

export type Baustein =
  | { art: 'MITARBEITER'; mitarbeiter: BausteinMitarbeiter }
  | { art: 'ABTEILUNG'; abteilung: NameMitId }
  | { art: 'POSITION'; position: NameMitId | null }
  | { art: 'FREI'; titel: string };

export function istUnbesetzt(karte: Karte): boolean {
  return karte.offen || karte.art === 'POSITION';
}

export function anzeigeName(karte: Karte): string {
  if (istUnbesetzt(karte)) return POSITION_OFFEN;
  return karte.titel ?? karte.stammName ?? '';
}

export function anzeigeRolle(karte: Karte): string | null {
  return karte.rolle ?? karte.stammRolle;
}

function naechsteNummer(ids: readonly string[], vorsatz: string): number {
  let hoechste = 0;
  for (const id of ids) {
    const nummer = id.startsWith(vorsatz) ? Number(id.slice(vorsatz.length)) : NaN;
    if (Number.isInteger(nummer)) hoechste = Math.max(hoechste, nummer);
  }
  return hoechste + 1;
}

export function neueKartenId(karten: readonly { id: string }[]): string {
  return `k-${naechsteNummer(karten.map((k) => k.id), 'k-')}`;
}

export function neueVerbindungsId(verbindungen: readonly { id: string }[]): string {
  return `v-${naechsteNummer(verbindungen.map((v) => v.id), 'v-')}`;
}

export function karteAusBaustein(baustein: Baustein, id: string, lage: Rechteck, stil: KartenStil): Karte {
  const leer: Karte = {
    id, art: baustein.art, mitarbeiterId: null, abteilungId: null, positionId: null, titel: null, rolle: null,
    x: lage.x, y: lage.y, breite: lage.breite, hoehe: lage.hoehe, gesperrt: false, stil,
    stammName: null, stammRolle: null, stammAbteilung: null, offen: false, stammFehlt: false,
  };
  switch (baustein.art) {
    case 'MITARBEITER':
      return {
        ...leer, mitarbeiterId: baustein.mitarbeiter.id, stammName: baustein.mitarbeiter.name,
        stammRolle: baustein.mitarbeiter.positionName, stammAbteilung: abteilungenText(baustein.mitarbeiter),
      };
    case 'ABTEILUNG':
      return { ...leer, abteilungId: baustein.abteilung.id, stammName: baustein.abteilung.name };
    case 'POSITION':
      return baustein.position
        ? { ...leer, offen: true, positionId: baustein.position.id, stammRolle: baustein.position.name }
        : { ...leer, offen: true, rolle: NEUE_STELLE };
    case 'FREI':
      return { ...leer, titel: baustein.titel };
  }
}

export function abteilungenText(mitarbeiter: BausteinMitarbeiter): string | null {
  return mitarbeiter.abteilungen.map((a) => a.name).join(', ') || null;
}

/** Setzt jemanden auf eine offene Stelle. Platz, Rolle, Farbe und Linien bleiben. */
export function besetzeKarte(karte: Karte, mitarbeiter: BausteinMitarbeiter): Karte {
  const rolleHingAmVorgaenger = karte.positionId === null && karte.rolle === null;
  const rolle = karte.rolle === NEUE_STELLE ? null : rolleHingAmVorgaenger ? karte.stammRolle : karte.rolle;
  const eigene = rolle === null && karte.positionId === null;
  return {
    ...karte, art: 'MITARBEITER', mitarbeiterId: mitarbeiter.id, titel: null, rolle,
    stammName: mitarbeiter.name, stammRolle: eigene ? mitarbeiter.positionName : karte.stammRolle,
    stammAbteilung: abteilungenText(mitarbeiter), offen: false, stammFehlt: false,
  };
}

export type RollenWahl = { positionId: number } | { text: string } | { stammdaten: true };

/** Rolle einer Karte ändern, nur im Organigramm. */
export function setzeRolle(karte: Karte, wahl: RollenWahl, bausteine: OrganigrammBausteine): Karte {
  if ('positionId' in wahl) {
    const name = bausteine.positionen.find((p) => p.id === wahl.positionId)?.name ?? karte.stammRolle;
    return { ...karte, positionId: wahl.positionId, rolle: null, stammRolle: name };
  }
  if ('text' in wahl) {
    const text = wahl.text.trim().slice(0, TEXT_MAX);
    if (text) return { ...karte, rolle: text };
    return karte.art === 'POSITION' && karte.positionId === null
      ? { ...karte, rolle: NEUE_STELLE }
      : { ...karte, rolle: null };
  }
  const mitarbeiter = bausteine.mitarbeiter.find((m) => m.id === karte.mitarbeiterId);
  return { ...karte, positionId: null, rolle: null, stammRolle: mitarbeiter?.positionName ?? null };
}

/** Nur die Felder, die der Server speichert; Namen aus den Stammdaten bleiben draußen. */
export function zumSpeichern(inhalt: OrganigrammInhalt): OrganigrammInhalt<KarteGespeichert> {
  return {
    ...inhalt,
    karten: inhalt.karten.map((k) => ({
      id: k.id, art: k.art, mitarbeiterId: k.mitarbeiterId, abteilungId: k.abteilungId, positionId: k.positionId,
      titel: k.titel, rolle: k.rolle, x: k.x, y: k.y, breite: k.breite, hoehe: k.hoehe, gesperrt: k.gesperrt, stil: k.stil,
    })),
  };
}
