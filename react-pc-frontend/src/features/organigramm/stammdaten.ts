import { abteilungenText } from './karten';
import type { BekannteIds, Karte, OrganigrammBausteine, OrganigrammInhalt } from './typen';

/** Wen der Nutzer im Editor vor sich hat. Nur das gilt nach dem Speichern als gesehen. */
export function bekannteIds(bausteine: OrganigrammBausteine): BekannteIds {
  return { mitarbeiterIds: bausteine.mitarbeiter.map((m) => m.id), abteilungIds: bausteine.abteilungen.map((a) => a.id) };
}

type Stammfelder = Pick<Karte, 'stammName' | 'stammRolle' | 'stammAbteilung' | 'offen' | 'stammFehlt'>;

function stammfelder(karte: Karte, bausteine: OrganigrammBausteine): Stammfelder {
  const { stammName, stammRolle, stammAbteilung, offen, stammFehlt } = karte;
  const position = bausteine.positionen.find((p) => p.id === karte.positionId);
  const positionFehlt = karte.positionId !== null && !position;
  switch (karte.art) {
    case 'FREI':
      return { stammName, stammRolle, stammAbteilung, offen, stammFehlt };
    case 'POSITION':
      return { stammName, stammRolle: position?.name ?? stammRolle, stammAbteilung, offen, stammFehlt: positionFehlt };
    case 'ABTEILUNG': {
      const abteilung = bausteine.abteilungen.find((a) => a.id === karte.abteilungId);
      return { stammName: abteilung?.name ?? stammName, stammRolle, stammAbteilung, offen, stammFehlt: !abteilung };
    }
    case 'MITARBEITER': {
      const mitarbeiter = bausteine.mitarbeiter.find((m) => m.id === karte.mitarbeiterId);
      const rolle = karte.positionId !== null ? position?.name ?? stammRolle : mitarbeiter ? mitarbeiter.positionName : stammRolle;
      return {
        stammName: mitarbeiter?.name ?? null, stammRolle: rolle, offen: !mitarbeiter, stammFehlt: positionFehlt,
        stammAbteilung: mitarbeiter ? abteilungenText(mitarbeiter) : stammAbteilung,
      };
    }
  }
}

/** Zieht nachgeladene Stammdaten auf die Karten nach, wie es der Server beim Laden macht. Unverändertes bleibt dasselbe Objekt. */
export function mitStammdaten(inhalt: OrganigrammInhalt, bausteine: OrganigrammBausteine): OrganigrammInhalt {
  let geaendert = false;
  const karten = inhalt.karten.map((karte) => {
    const neu = stammfelder(karte, bausteine);
    if ((Object.keys(neu) as (keyof Stammfelder)[]).every((feld) => neu[feld] === karte[feld])) return karte;
    geaendert = true;
    return { ...karte, ...neu };
  });
  return geaendert ? { ...inhalt, karten } : inhalt;
}
