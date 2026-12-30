import {
  ConnectionLineType, ConnectionMode, ReactFlow, SelectionMode, useReactFlow, useReactFlowStoreApi, useViewportStore,
  type EdgeChangeset, type NodeChangeset,
} from '@xyflow/react';
import '@xyflow/react/dist/base.css';
import { useEffect, useMemo, useRef, useState, type CSSProperties, type DragEvent, type KeyboardEvent } from 'react';
import { blattMasse } from '../blatt';
import { blattFarben } from '../blatt/blattFarben';
import type { BlattLogo } from '../blatt/useBlattLogo';
import { PX_JE_MM } from '../einrasten';
import { schliesseEingabeAb } from '../eingabeAbschliessen';
import type { OrganigrammFirma, OrganigrammInhalt, Punkt } from '../typen';
import { bausteinSchluessel, istBaustein, istMitarbeiter, offeneStelleBei } from './ablage';
import { KartenAktionenKontext, type KartenAktionen } from './aktionen';
import { BlattEbene, Hilfslinien } from './BlattEbene';
import { KartenKnoten } from './KartenKnoten';
import { baueKanten, baueKnoten, type KartenKnotenTyp, type LinienKantenTyp } from './knoten';
import { LinienKante } from './LinienKante';
import { useEreignis } from './useEreignis';
import { useKartenZug, type ZugOptionen } from './useKartenZug';
import { useVerbinden } from './useVerbinden';
import './zeichenflaeche.css';

const KNOTEN_ARTEN = { karte: KartenKnoten };
const KANTEN_ARTEN = { linie: LinienKante };
const MIT_TASTE = ['Shift', 'Meta', 'Control'];
const SCHIEBEN_MIT = [1, 2];
const NICHTS: ReadonlySet<string> = new Set();

export interface Auswahl {
  karten: ReadonlySet<string>;
  linien: ReadonlySet<string>;
}
export const KEINE_AUSWAHL: Auswahl = { karten: NICHTS, linien: NICHTS };

export interface FlaechenBearbeitung {
  optionen: ZugOptionen;
  umbenennenId: string | null;
  markiert: ReadonlySet<string>;
  onAendere: (bezeichnung: string, neu: OrganigrammInhalt | ((alt: OrganigrammInhalt) => OrganigrammInhalt)) => void;
  onMelde: (text: string) => void;
  onUmbenennen: (id: string) => void;
  onUmbenannt: (id: string, text: string | null) => void;
  onDarunter: (id: string) => void;
  onAblage: (schluessel: string, ort: Punkt, stelleId: string | null) => void;
}

interface ZeichenflaecheProps {
  inhalt: OrganigrammInhalt;
  firma: OrganigrammFirma;
  logo: BlattLogo | null;
  auswahl: Auswahl;
  onAuswahl: (auswahl: Auswahl) => void;
  /** Fehlt sie, ist das Blatt nur zum Ansehen. */
  bearbeitung: FlaechenBearbeitung | null;
}

const NUR_LESEN: ZugOptionen = { raster: null, einrasten: false, untergebeneMitnehmen: false };

/** Neue Auswahl aus den Änderungen von React Flow; dieselbe Menge, wenn sich nichts geändert hat. */
function mitAenderungen(bisher: ReadonlySet<string>, ids: readonly string[], von: (id: string) => readonly { type: string }[]): ReadonlySet<string> {
  let neu: Set<string> | null = null;
  for (const id of ids) {
    for (const aenderung of von(id)) {
      if (aenderung.type !== 'select') continue;
      const { selected } = aenderung as { type: string; selected: boolean };
      if ((neu ?? bisher).has(id) === selected) continue;
      neu ??= new Set(bisher);
      if (selected) neu.add(id); else neu.delete(id);
    }
  }
  return neu ?? bisher;
}

/** Die Zeichenfläche: Papier, Karten und Linien mit Ziehen, Einrasten, Verbinden und Auswahl. */
export function Zeichenflaeche({ inhalt, firma, logo, auswahl, onAuswahl, bearbeitung }: ZeichenflaecheProps) {
  const nurLesen = bearbeitung === null;
  const optionen = bearbeitung?.optionen ?? NUR_LESEN;
  const { screenToFlowPosition } = useReactFlow();
  const { viewportStore } = useReactFlowStoreApi();
  const zoom = useViewportStore((s) => Math.round(s.transform[2] * 50) / 50 || 0.02);
  const [ablageZielId, setAblageZielId] = useState<string | null>(null);
  const { f } = blattMasse(inhalt.format, inhalt.ausrichtung);
  const behaelter = useRef<HTMLDivElement>(null);

  // Die Auswahl wechselt schon beim Drücken, noch bevor ein Feld in der Leiste den Fokus verliert.
  useEffect(() => {
    const flaeche = behaelter.current;
    const druecken = (e: PointerEvent) => {
      if (!(e.target instanceof Node && document.activeElement?.contains(e.target))) schliesseEingabeAb();
    };
    flaeche?.addEventListener('pointerdown', druecken, true);
    return () => flaeche?.removeEventListener('pointerdown', druecken, true);
  }, []);

  const zug = useKartenZug(inhalt, optionen, () => viewportStore.getState().transform[2], (text, neu) => bearbeitung?.onAendere(text, neu));
  const verbinden = useVerbinden(inhalt, (text, neu) => bearbeitung?.onAendere(text, neu), (text) => bearbeitung?.onMelde(text));
  const { sicht } = zug;

  const markiert = bearbeitung?.markiert ?? NICHTS;
  const umbenennenId = bearbeitung?.umbenennenId ?? null;
  const knoten = useMemo(
    () => baueKnoten(sicht.karten, { schriftPt: sicht.schriftPt, f, nurLesen, gewaehlt: auswahl.karten, umbenennenId, markiert, ablageZielId }),
    [sicht, f, nurLesen, auswahl.karten, umbenennenId, markiert, ablageZielId],
  );
  const kanten = useMemo(() => baueKanten(sicht.verbindungen, auswahl.linien, f, nurLesen), [sicht.verbindungen, auswahl.linien, f, nurLesen]);
  const blatt = useMemo(() => ({ format: inhalt.format, ausrichtung: inhalt.ausrichtung, titel: inhalt.titel }), [inhalt.format, inhalt.ausrichtung, inhalt.titel]);

  // Karten- und Linienauswahl kommen kurz hintereinander: immer auf dem neuesten Stand weiterrechnen.
  const letzteAuswahl = useRef(auswahl);
  useEffect(() => { letzteAuswahl.current = auswahl; }, [auswahl]);
  const waehle = (neu: Auswahl) => {
    letzteAuswahl.current = neu;
    onAuswahl(neu);
  };
  const beiKnoten = (aenderungen: NodeChangeset<KartenKnotenTyp>) => {
    const karten = mitAenderungen(letzteAuswahl.current.karten, inhalt.karten.map((k) => k.id), (id) => aenderungen.getForNode(id));
    if (karten !== letzteAuswahl.current.karten) waehle({ ...letzteAuswahl.current, karten });
  };
  const beiKanten = (aenderungen: EdgeChangeset<LinienKantenTyp>) => {
    const linien = mitAenderungen(letzteAuswahl.current.linien, inhalt.verbindungen.map((v) => v.id), (id) => aenderungen.getForEdge(id));
    if (linien !== letzteAuswahl.current.linien) waehle({ ...letzteAuswahl.current, linien });
  };

  const umbenannt = useEreignis((id: string, text: string | null) => {
    bearbeitung?.onUmbenannt(id, text);
    // Der Fokus gehört danach wieder der Karte, damit Entf und Pfeile weitergehen.
    requestAnimationFrame(() => behaelter.current?.querySelector<HTMLElement>(`.react-flow__node[data-id="${id}"]`)?.focus({ preventScroll: true }));
  });
  const darunter = useEreignis((id: string) => bearbeitung?.onDarunter(id));
  const groesseBeginnt = useEreignis(zug.beginneGroesse);
  const groesseZieht = useEreignis(zug.zieheGroesse);
  const groesseEndet = useEreignis(zug.beende);
  const aktionen = useMemo<KartenAktionen>(
    () => ({ umbenannt, darunter, groesseBeginnt, groesseZieht, groesseEndet }),
    [umbenannt, darunter, groesseBeginnt, groesseZieht, groesseEndet],
  );

  const punktMm = (e: DragEvent): Punkt => {
    const p = screenToFlowPosition({ x: e.clientX, y: e.clientY });
    return { x: p.x / PX_JE_MM, y: p.y / PX_JE_MM };
  };
  const ueberBlatt = (e: DragEvent) => {
    if (nurLesen || !istBaustein(e)) return;
    e.preventDefault();
    e.dataTransfer.dropEffect = 'copy';
    setAblageZielId(istMitarbeiter(e) ? offeneStelleBei(inhalt, punktMm(e)) : null);
  };
  const ablegen = (e: DragEvent) => {
    if (nurLesen || !istBaustein(e)) return;
    e.preventDefault();
    setAblageZielId(null);
    const ort = punktMm(e);
    bearbeitung?.onAblage(bausteinSchluessel(e), ort, istMitarbeiter(e) ? offeneStelleBei(inhalt, ort) : null);
  };
  const taste = (e: KeyboardEvent) => {
    if (e.key === 'Escape' && zug.zieht) {
      e.stopPropagation();
      zug.breche();
      return;
    }
    const id = (e.target as HTMLElement).matches('.react-flow__node') ? (e.target as HTMLElement).getAttribute('data-id') : null;
    if (e.key !== 'Enter' || !id || nurLesen) return;
    e.preventDefault();
    if (auswahl.karten.has(id) && auswahl.karten.size === 1) bearbeitung?.onUmbenennen(id);
    else waehle({ karten: new Set([id]), linien: NICHTS });
  };

  return (
    <div
      ref={behaelter} className="org-flaeche h-full w-full" data-testid="zeichenflaeche" data-verbindet={verbinden.verbindet || undefined}
      style={{ ...blattFarben(firma.farbe), '--zoom': zoom } as CSSProperties}
      onDragOver={ueberBlatt} onDragLeave={() => setAblageZielId(null)} onDrop={ablegen} onKeyDown={taste}
    >
      <KartenAktionenKontext value={aktionen}>
        <ReactFlow<KartenKnotenTyp, LinienKantenTyp>
          nodes={knoten} edges={kanten} nodeTypes={KNOTEN_ARTEN} edgeTypes={KANTEN_ARTEN}
          onNodesChange={beiKnoten} onEdgesChange={beiKanten}
          onNodeDragStart={(e, k) => zug.beginneVerschieben(k.id, [...letzteAuswahl.current.karten], e.shiftKey)}
          onNodeDrag={(e, k) => zug.ziehe(k.position.x, k.position.y, e.altKey)}
          onNodeDragStop={zug.beende}
          onNodeDoubleClick={(_, k) => bearbeitung?.onUmbenennen(k.id)}
          onConnectStart={verbinden.beginnt} onConnect={verbinden.verbunden} onConnectEnd={verbinden.endet}
          onReconnectStart={verbinden.umhaengenBeginnt} onReconnect={verbinden.umgehaengt} onReconnectEnd={verbinden.umhaengenEndet}
          isValidConnection={verbinden.erlaubt}
          connectionMode={ConnectionMode.Loose} connectionLineType={ConnectionLineType.Step} connectionRadius={26 / zoom} reconnectRadius={9 / zoom}
          nodesDraggable={!nurLesen} nodesConnectable={!nurLesen} elementsSelectable={!nurLesen} nodesFocusable={!nurLesen} edgesFocusable={false}
          selectionOnDrag={!nurLesen} selectionMode={SelectionMode.Partial} selectionKeyCode={null} multiSelectionKeyCode={MIT_TASTE}
          panOnDrag={nurLesen ? true : SCHIEBEN_MIT} panActivationKeyCode="Space" panOnScroll zoomOnDoubleClick={false}
          deleteKeyCode={null} disableKeyboardA11y elevateNodesOnSelect elevateEdgesOnSelect={false} nodeDragThreshold={0}
          minZoom={0.1} maxZoom={4} forceColorMode="light"
          // Ein Teil des Blatts darf außerhalb liegen, dafür gibt es Verschieben und Zoom (Ausnahme der Design-Prüfung).
          data-kuerzung-erlaubt
        >
          <BlattEbene blatt={blatt} firma={firma} logo={logo} raster={nurLesen ? null : optionen.raster} />
          <Hilfslinien linien={zug.hilfslinien} />
        </ReactFlow>
      </KartenAktionenKontext>
    </div>
  );
}
