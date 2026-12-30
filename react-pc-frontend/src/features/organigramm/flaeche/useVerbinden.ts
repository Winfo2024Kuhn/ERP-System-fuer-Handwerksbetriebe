import type { Connection, FinalConnectionState } from '@xyflow/react';
import { useRef, useState } from 'react';
import { MAX_LINIEN, ZU_VIELE_LINIEN } from '../karten';
import { besteSeiten, GEGENSEITE } from '../linien';
import type { KartenSeite, OrganigrammInhalt } from '../typen';
import { haengeUm, verbinde, verbindungErlaubt } from '../verbinden';
import type { LinienKantenTyp } from './knoten';

const alsSeite = (wert: string | null | undefined): KartenSeite | null => (wert && wert in GEGENSEITE ? wert as KartenSeite : null);

function karteUnterZeiger(event: MouseEvent | TouchEvent): string | null {
  const punkt = 'changedTouches' in event ? event.changedTouches[0] : event;
  const treffer = document.elementsFromPoint?.(punkt.clientX, punkt.clientY) ?? [];
  for (const element of treffer) {
    const id = element.closest('.react-flow__node')?.getAttribute('data-id');
    if (id) return id;
  }
  return null;
}

/** Linien ziehen und umhängen. Loslassen geht auf dem Anfasspunkt oder irgendwo auf der Karte. */
export function useVerbinden(
  inhalt: OrganigrammInhalt, uebernehme: (bezeichnung: string, neu: OrganigrammInhalt) => void, melde: (text: string) => void,
) {
  const [verbindet, setVerbindet] = useState(false);
  /** Linie, deren Ende gerade gezogen wird, und welches Ende fest bleibt. */
  const umhaengen = useRef<{ id: string; fest: 'source' | 'target' } | null>(null);
  const erledigt = useRef(false);

  const versuche = (von: string, vonSeite: KartenSeite, nach: string, nachSeite: KartenSeite | null) => {
    if (inhalt.verbindungen.length >= MAX_LINIEN) {
      melde(ZU_VIELE_LINIEN);
      return;
    }
    const neu = verbinde(inhalt, { von, vonSeite, nach, nachSeite });
    if (neu !== inhalt) uebernehme('Karten verbunden', neu);
    else if (von !== nach) melde('Die beiden Karten sind schon verbunden.');
  };

  const haenge = (id: string, c: Connection) => {
    const alt = inhalt.verbindungen.find((v) => v.id === id);
    const vonSeite = alsSeite(c.sourceHandle);
    const nachSeite = alsSeite(c.targetHandle);
    if (!alt || !vonSeite || !nachSeite) return;
    const neu = haengeUm(inhalt, id, { von: c.source, vonSeite, nach: c.target, nachSeite });
    if (neu !== inhalt) uebernehme('Linie umgehängt', neu);
    else if (c.source !== c.target) melde('Die beiden Karten sind schon verbunden.');
  };

  return {
    verbindet,
    erlaubt: (c: Connection | LinienKantenTyp) => verbindungErlaubt(inhalt, c.source, c.target, umhaengen.current?.id),
    beginnt: () => { erledigt.current = false; setVerbindet(true); },
    umhaengenBeginnt: (_: unknown, kante: LinienKantenTyp, fest: 'source' | 'target') => { umhaengen.current = { id: kante.id, fest }; },
    verbunden: (c: Connection) => {
      const vonSeite = alsSeite(c.sourceHandle);
      if (!vonSeite) return;
      erledigt.current = true;
      versuche(c.source, vonSeite, c.target, alsSeite(c.targetHandle));
    },
    umgehaengt: (kante: LinienKantenTyp, c: Connection) => {
      erledigt.current = true;
      haenge(kante.id, c);
    },
    /** Kein Anfasspunkt getroffen: Liegt eine Karte unter dem Zeiger, zählt die passende Seite. */
    endet: (event: MouseEvent | TouchEvent, zustand: FinalConnectionState) => {
      setVerbindet(false);
      const linie = umhaengen.current;
      if (erledigt.current || !zustand.fromHandle?.id) return;
      const ziel = karteUnterZeiger(event);
      const start = zustand.fromHandle.nodeId;
      const startSeite = alsSeite(zustand.fromHandle.id);
      if (!ziel || !startSeite || ziel === start) return;
      if (!linie) {
        versuche(start, startSeite, ziel, null);
        return;
      }
      const a = inhalt.karten.find((k) => k.id === start);
      const b = inhalt.karten.find((k) => k.id === ziel);
      if (!a || !b) return;
      const zielSeite = besteSeiten(a, b)[1];
      haenge(linie.id, linie.fest === 'source'
        ? { source: start, sourceHandle: startSeite, target: ziel, targetHandle: zielSeite }
        : { source: ziel, sourceHandle: zielSeite, target: start, targetHandle: startSeite });
    },
    umhaengenEndet: () => { umhaengen.current = null; },
  };
}
