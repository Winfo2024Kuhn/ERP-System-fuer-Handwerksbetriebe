import { standardKarte } from './anordnen';
import {
  begrenze, blattMasse, KARTE_BREITE_MAX, KARTE_BREITE_MIN, KARTE_HOEHE_MAX, KARTE_HOEHE_MIN, klemmeInFlaeche, runde, umfang, zeichenflaeche,
} from './blatt';
import { freierPlatz } from './freierPlatz';
import { karteAusBaustein, neueKartenId, neueVerbindungsId, type Baustein } from './karten';
import { stilFuerNeue } from './stil';
import type { Karte, KartenSeite, OrganigrammInhalt, Punkt, Rechteck, Verbindung } from './typen';
import { mitLinien } from './verbinden';

/** Alle Änderungen am Blatt als reine Funktionen: alter Inhalt hinein, neuer Inhalt heraus. */

const flaecheVon = (inhalt: OrganigrammInhalt) => zeichenflaeche(inhalt.format, inhalt.ausrichtung);

export function aendereKarten(inhalt: OrganigrammInhalt, ids: readonly string[], aendere: (karte: Karte) => Karte): OrganigrammInhalt {
  const menge = new Set(ids);
  return { ...inhalt, karten: inhalt.karten.map((k) => (menge.has(k.id) ? aendere(k) : k)) };
}

/** Welche Karten beim Ziehen mitgehen. Festgesetzte bleiben stehen und mit ihnen alles darunter. */
export function bewegteKarten(inhalt: OrganigrammInhalt, ids: readonly string[], untergebeneMitnehmen: boolean): Set<string> {
  const fest = new Set(inhalt.karten.filter((k) => k.gesperrt).map((k) => k.id));
  const ergebnis = new Set(ids.filter((id) => !fest.has(id)));
  if (!untergebeneMitnehmen) return ergebnis;
  const kinder = new Map<string, string[]>();
  for (const v of inhalt.verbindungen) kinder.set(v.von, [...(kinder.get(v.von) ?? []), v.nach]);
  const offen = [...ergebnis];
  while (offen.length) {
    for (const kind of kinder.get(offen.pop()!) ?? []) {
      if (fest.has(kind) || ergebnis.has(kind)) continue;
      ergebnis.add(kind);
      offen.push(kind);
    }
  }
  return ergebnis;
}

/** Kürzt eine Verschiebung so, dass die Gruppe als Ganzes auf dem Blatt bleibt. */
export function erlaubteVerschiebung(gruppe: Rechteck, flaeche: Rechteck, dx: number, dy: number): Punkt {
  return {
    x: begrenze(dx, flaeche.x - gruppe.x, flaeche.x + flaeche.breite - gruppe.x - gruppe.breite),
    y: begrenze(dy, flaeche.y - gruppe.y, flaeche.y + flaeche.hoehe - gruppe.y - gruppe.hoehe),
  };
}

export function verschiebe(inhalt: OrganigrammInhalt, ids: ReadonlySet<string>, dx: number, dy: number): OrganigrammInhalt {
  const gruppe = umfang(inhalt.karten.filter((k) => ids.has(k.id)));
  if (!gruppe) return inhalt;
  const weg = erlaubteVerschiebung(gruppe, flaecheVon(inhalt), dx, dy);
  if (weg.x === 0 && weg.y === 0) return inhalt;
  const karten = inhalt.karten.map((k) => (ids.has(k.id) ? { ...k, x: runde(k.x + weg.x), y: runde(k.y + weg.y) } : k));
  return mitLinien({ ...inhalt, karten }, ids);
}

function gueltigeLage(lage: Rechteck, flaeche: Rechteck): Rechteck {
  return klemmeInFlaeche({
    x: lage.x, y: lage.y,
    breite: runde(begrenze(lage.breite, KARTE_BREITE_MIN, KARTE_BREITE_MAX)),
    hoehe: runde(begrenze(lage.hoehe, KARTE_HOEHE_MIN, KARTE_HOEHE_MAX)),
  }, flaeche);
}

export function setzeLage(inhalt: OrganigrammInhalt, id: string, lage: Rechteck): OrganigrammInhalt {
  const karte = inhalt.karten.find((k) => k.id === id);
  if (!karte || karte.gesperrt) return inhalt;
  const neu = gueltigeLage(lage, flaecheVon(inhalt));
  return mitLinien(aendereKarten(inhalt, [id], (k) => ({ ...k, ...neu })), new Set([id]));
}

/** Neue Größe für alle (oder die gewählten) Karten; die Mitte bleibt, Festgesetzte auch. */
export function setzeGroesseAlle(inhalt: OrganigrammInhalt, groesse: { breite?: number; hoehe?: number }, ids?: readonly string[]): OrganigrammInhalt {
  const flaeche = flaecheVon(inhalt);
  const betroffen = inhalt.karten.filter((k) => !k.gesperrt && (!ids || ids.includes(k.id))).map((k) => k.id);
  const neu = aendereKarten(inhalt, betroffen, (k) => {
    const breite = groesse.breite ?? k.breite;
    const hoehe = groesse.hoehe ?? k.hoehe;
    return { ...k, ...gueltigeLage({ x: runde(k.x + (k.breite - breite) / 2), y: runde(k.y + (k.hoehe - hoehe) / 2), breite, hoehe }, flaeche) };
  });
  return mitLinien(neu, new Set(betroffen));
}

export function loesche(inhalt: OrganigrammInhalt, kartenIds: readonly string[], verbindungsIds: readonly string[]): OrganigrammInhalt {
  const weg = new Set(inhalt.karten.filter((k) => kartenIds.includes(k.id) && !k.gesperrt).map((k) => k.id));
  const linienWeg = new Set(verbindungsIds);
  const verbindungen = inhalt.verbindungen.filter((v) => !linienWeg.has(v.id) && !weg.has(v.von) && !weg.has(v.nach));
  if (weg.size === 0 && verbindungen.length === inhalt.verbindungen.length) return inhalt;
  const eltern = new Set(inhalt.verbindungen.filter((v) => !verbindungen.includes(v)).map((v) => v.von));
  return mitLinien({ ...inhalt, karten: inhalt.karten.filter((k) => !weg.has(k.id)), verbindungen }, eltern);
}

export interface Ausschnitt {
  karten: Karte[];
  verbindungen: Verbindung[];
}

export function kopiere(inhalt: OrganigrammInhalt, ids: readonly string[]): Ausschnitt {
  const menge = new Set(ids);
  return {
    karten: inhalt.karten.filter((k) => menge.has(k.id)),
    verbindungen: inhalt.verbindungen.filter((v) => menge.has(v.von) && menge.has(v.nach)),
  };
}

export function fuegeEin(inhalt: OrganigrammInhalt, ausschnitt: Ausschnitt): { inhalt: OrganigrammInhalt; neueIds: string[] } {
  const gruppe = umfang(ausschnitt.karten);
  if (!gruppe) return { inhalt, neueIds: [] };
  const versatz = 5 * blattMasse(inhalt.format, inhalt.ausrichtung).f;
  const flaeche = flaecheVon(inhalt);
  let weg = erlaubteVerschiebung(gruppe, flaeche, versatz, versatz);
  if (weg.x < 0.5 && weg.y < 0.5) weg = erlaubteVerschiebung(gruppe, flaeche, -versatz, -versatz);
  const neueId = new Map<string, string>();
  const karten = [...inhalt.karten];
  for (const k of ausschnitt.karten) {
    const id = neueKartenId(karten);
    neueId.set(k.id, id);
    karten.push(klemmeInFlaeche({ ...k, id, gesperrt: false, x: k.x + weg.x, y: k.y + weg.y }, flaeche));
  }
  const verbindungen = [...inhalt.verbindungen];
  for (const v of ausschnitt.verbindungen) {
    verbindungen.push({ ...v, id: neueVerbindungsId(verbindungen), von: neueId.get(v.von)!, nach: neueId.get(v.nach)!, punkte: [] });
  }
  const neueIds = [...neueId.values()];
  return { inhalt: mitLinien({ ...inhalt, karten, verbindungen }, new Set(neueIds)), neueIds };
}

export type Ausrichtung = 'LINKS' | 'MITTE_X' | 'RECHTS' | 'OBEN' | 'MITTE_Y' | 'UNTEN';

export function richteAus(inhalt: OrganigrammInhalt, ids: readonly string[], wie: Ausrichtung): OrganigrammInhalt {
  const gruppe = umfang(inhalt.karten.filter((k) => ids.includes(k.id)));
  if (!gruppe) return inhalt;
  const frei = inhalt.karten.filter((k) => ids.includes(k.id) && !k.gesperrt).map((k) => k.id);
  const neu = aendereKarten(inhalt, frei, (k) => {
    switch (wie) {
      case 'LINKS': return { ...k, x: gruppe.x };
      case 'MITTE_X': return { ...k, x: runde(gruppe.x + (gruppe.breite - k.breite) / 2) };
      case 'RECHTS': return { ...k, x: runde(gruppe.x + gruppe.breite - k.breite) };
      case 'OBEN': return { ...k, y: gruppe.y };
      case 'MITTE_Y': return { ...k, y: runde(gruppe.y + (gruppe.hoehe - k.hoehe) / 2) };
      case 'UNTEN': return { ...k, y: runde(gruppe.y + gruppe.hoehe - k.hoehe) };
    }
  });
  return mitLinien(neu, new Set(frei));
}

/** Gleiche Abstände; die äußeren Karten bleiben stehen. */
export function verteile(inhalt: OrganigrammInhalt, ids: readonly string[], wie: 'WAAGERECHT' | 'SENKRECHT'): OrganigrammInhalt {
  const waagerecht = wie === 'WAAGERECHT';
  const beginn = (k: Karte) => (waagerecht ? k.x : k.y);
  const mass = (k: Karte) => (waagerecht ? k.breite : k.hoehe);
  const reihe = inhalt.karten.filter((k) => ids.includes(k.id) && !k.gesperrt).sort((a, b) => beginn(a) - beginn(b));
  if (reihe.length < 3) return inhalt;
  const letzte = reihe[reihe.length - 1];
  const luecke = (beginn(letzte) + mass(letzte) - beginn(reihe[0]) - reihe.reduce((s, k) => s + mass(k), 0)) / (reihe.length - 1);
  const neu = new Map<string, number>();
  let stelle = beginn(reihe[0]);
  for (const k of reihe) {
    neu.set(k.id, runde(stelle));
    stelle += mass(k) + luecke;
  }
  const verschoben = aendereKarten(inhalt, [...neu.keys()], (k) => (waagerecht ? { ...k, x: neu.get(k.id)! } : { ...k, y: neu.get(k.id)! }));
  return mitLinien(verschoben, new Set(neu.keys()));
}

/** Größe einer neuen Karte: wie die zuletzt eingesetzte, sonst Standard für das Blatt. */
function neueGroesse(inhalt: OrganigrammInhalt): { breite: number; hoehe: number } {
  const letzte = inhalt.karten[inhalt.karten.length - 1];
  return letzte ? { breite: letzte.breite, hoehe: letzte.hoehe } : standardKarte(blattMasse(inhalt.format, inhalt.ausrichtung).f);
}

export interface EinsetzErgebnis {
  inhalt: OrganigrammInhalt;
  id: string;
}

/** Setzt einen Baustein mit der Mitte an `wo`; mit `genau` ohne Ausweichen (losgelassen mit der Maus). */
export function setzeEin(inhalt: OrganigrammInhalt, baustein: Baustein, wo: Punkt, genau = false): EinsetzErgebnis {
  const flaeche = flaecheVon(inhalt);
  const groesse = neueGroesse(inhalt);
  const wunsch = klemmeInFlaeche({ x: wo.x - groesse.breite / 2, y: wo.y - groesse.hoehe / 2, ...groesse }, flaeche);
  const platz = genau ? wunsch : freierPlatz(wunsch, inhalt.karten, flaeche, groesse.hoehe * 0.2);
  const id = neueKartenId(inhalt.karten);
  const karte = karteAusBaustein(baustein, id, { ...groesse, x: platz.x, y: platz.y }, stilFuerNeue(inhalt.karten, baustein.art));
  return { id, inhalt: { ...inhalt, karten: [...inhalt.karten, karte] } };
}

/** Das Plus unter einer Karte: neue Karte neben oder unter die Geschwister, gleich verbunden. */
export function darunterHinzufuegen(inhalt: OrganigrammInhalt, elternId: string, baustein: Baustein): EinsetzErgebnis {
  const eltern = inhalt.karten.find((k) => k.id === elternId);
  if (!eltern) return { inhalt, id: elternId };
  const linien = inhalt.verbindungen.filter((v) => v.von === elternId);
  const letzteLinie = linien[linien.length - 1];
  const geschwister = letzteLinie && inhalt.karten.find((k) => k.id === letzteLinie.nach);
  const abstand = eltern.hoehe * 0.4;
  let mitte: Punkt = { x: eltern.x + eltern.breite / 2, y: eltern.y + eltern.hoehe * 2.25 };
  let seiten: [KartenSeite, KartenSeite] = ['UNTEN', 'OBEN'];
  if (letzteLinie && geschwister) {
    seiten = [letzteLinie.vonSeite, letzteLinie.nachSeite];
    const m = { x: geschwister.x + geschwister.breite / 2, y: geschwister.y + geschwister.hoehe / 2 };
    const gestapelt = letzteLinie.nachSeite === 'LINKS' || letzteLinie.nachSeite === 'RECHTS';
    mitte = gestapelt ? { x: m.x, y: m.y + geschwister.hoehe + abstand } : { x: m.x + geschwister.breite + abstand, y: m.y };
  }
  const gesetzt = setzeEin(inhalt, baustein, mitte);
  const verbindung: Verbindung = {
    id: neueVerbindungsId(inhalt.verbindungen), von: elternId, nach: gesetzt.id, vonSeite: seiten[0], nachSeite: seiten[1], linie: 'DURCHGEZOGEN', punkte: [],
  };
  return { id: gesetzt.id, inhalt: mitLinien({ ...gesetzt.inhalt, verbindungen: [...inhalt.verbindungen, verbindung] }, new Set()) };
}
