import { Position, type Edge, type Node, type NodeHandle } from '@xyflow/react';
import { PX_JE_MM } from '../einrasten';
import { anzeigeName, anzeigeRolle } from '../karten';
import { anker } from '../linien';
import type { Karte, KartenSeite, Verbindung } from '../typen';

/** Übersetzt Karten und Linien in die Objekte von React Flow. Unveränderte behalten ihr Objekt, damit nur Bewegtes neu zeichnet. */

export const SEITEN: Record<KartenSeite, Position> = {
  OBEN: Position.Top, RECHTS: Position.Right, UNTEN: Position.Bottom, LINKS: Position.Left,
};
const ALLE_SEITEN = Object.keys(SEITEN) as KartenSeite[];

export type KartenKnotenTyp = Node<{
  karte: Karte;
  schriftPt: number;
  f: number;
  nurLesen: boolean;
  /** Genau diese eine Karte ist gewählt: Griffe und Plus zeigen. */
  einzeln: boolean;
  umbenennen: boolean;
  markiert: boolean;
  ablageZiel: boolean;
}, 'karte'>;

export type LinienKantenTyp = Edge<{ verbindung: Verbindung; f: number }, 'linie'>;

export interface KnotenUmgebung {
  schriftPt: number;
  f: number;
  nurLesen: boolean;
  gewaehlt: ReadonlySet<string>;
  umbenennenId: string | null;
  markiert: ReadonlySet<string>;
  ablageZielId: string | null;
}

const knotenSpeicher = new WeakMap<Karte, { schluessel: string; knoten: KartenKnotenTyp }>();
const kantenSpeicher = new WeakMap<Verbindung, { schluessel: string; kante: LinienKantenTyp }>();

function vorlesetext(karte: Karte): string {
  return [anzeigeName(karte), anzeigeRolle(karte), karte.gesperrt ? 'festgesetzt' : null].filter(Boolean).join(', ');
}

export function baueKnoten(karten: readonly Karte[], u: KnotenUmgebung): KartenKnotenTyp[] {
  return karten.map((karte) => {
    const gewaehlt = u.gewaehlt.has(karte.id);
    const daten = {
      nurLesen: u.nurLesen, einzeln: gewaehlt && u.gewaehlt.size === 1, umbenennen: u.umbenennenId === karte.id,
      markiert: u.markiert.has(karte.id), ablageZiel: u.ablageZielId === karte.id,
    };
    const schluessel = [gewaehlt, u.schriftPt, u.f, ...Object.values(daten)].join('|');
    const bekannt = knotenSpeicher.get(karte);
    if (bekannt?.schluessel === schluessel) return bekannt.knoten;
    const width = karte.breite * PX_JE_MM;
    const height = karte.hoehe * PX_JE_MM;
    const ohneOrt = { x: 0, y: 0, breite: width, hoehe: height };
    const handles: NodeHandle[] = ALLE_SEITEN.map((seite) => {
      const p = anker(ohneOrt, seite);
      return { id: seite, type: 'source', position: SEITEN[seite], x: p.x - 0.5, y: p.y - 0.5, width: 1, height: 1 };
    });
    const knoten: KartenKnotenTyp = {
      id: karte.id, type: 'karte', position: { x: karte.x * PX_JE_MM, y: karte.y * PX_JE_MM },
      width, height, measured: { width, height }, handles, selected: gewaehlt,
      draggable: !u.nurLesen && !karte.gesperrt && !daten.umbenennen, ariaLabel: vorlesetext(karte),
      data: { karte, schriftPt: u.schriftPt, f: u.f, ...daten },
    };
    knotenSpeicher.set(karte, { schluessel, knoten });
    return knoten;
  });
}

export function baueKanten(verbindungen: readonly Verbindung[], gewaehlt: ReadonlySet<string>, f: number, nurLesen: boolean): LinienKantenTyp[] {
  return verbindungen.map((verbindung) => {
    const selected = gewaehlt.has(verbindung.id);
    const schluessel = `${selected}|${f}|${nurLesen}`;
    const bekannt = kantenSpeicher.get(verbindung);
    if (bekannt?.schluessel === schluessel) return bekannt.kante;
    const kante: LinienKantenTyp = {
      id: verbindung.id, type: 'linie', source: verbindung.von, target: verbindung.nach,
      sourceHandle: verbindung.vonSeite, targetHandle: verbindung.nachSeite, selected,
      selectable: !nurLesen, focusable: false, reconnectable: selected && !nurLesen, zIndex: selected ? 5 : 0,
      ariaLabel: 'Verbindung', data: { verbindung, f },
    };
    kantenSpeicher.set(verbindung, { schluessel, kante });
    return kante;
  });
}
