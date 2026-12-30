import { ReactFlowProvider } from '@xyflow/react';
import { LayoutTemplate, PanelLeftOpen, PanelRightOpen } from 'lucide-react';
import { useMemo, useState } from 'react';
import DocumentPreviewModal from '../../components/DocumentPreviewModal';
import { Button } from '../../components/ui/button';
import { useToast } from '../../components/ui/toast';
import { standardSchrift } from './anordnen';
import { betroffeneKarten, findeBaustein, hinweisText, neuzugaenge } from './bausteine';
import { blattMasse, lesbarkeitsHinweis } from './blatt';
import { useBlattLogo } from './blatt/useBlattLogo';
import { useBlattEinpassen, useSichtMitte } from './flaeche/useBlattEinpassen';
import { KEINE_AUSWAHL, Zeichenflaeche, type Auswahl } from './flaeche/Zeichenflaeche';
import { BausteinLeiste } from './leisten/BausteinLeiste';
import { useAbschnitte } from './leisten/useAbschnitte';
import { EditorFuss, type EditorOptionen } from './leisten/EditorFuss';
import { EditorKopf } from './leisten/EditorKopf';
import { Eigenschaften } from './leisten/Eigenschaften';
import { HinweisStreifen } from './leisten/HinweisStreifen';
import { KonfliktDialog } from './KonfliktDialog';
import { OrganigrammAnsicht } from './OrganigrammAnsicht';
import { mitStammdaten } from './stammdaten';
import { StaendePanel } from './stand/StaendePanel';
import { StandAnsicht } from './stand/StandAnsicht';
import type { Organigramm, OrganigrammBausteine, OrganigrammInhalt, OrganigrammStandZeile } from './typen';
import { useEditorAktionen } from './useEditorAktionen';
import { useEditorVerlauf } from './useEditorVerlauf';
import { useOrganigrammPdf } from './useOrganigrammPdf';
import { useSpeichern } from './useSpeichern';
import { useSpeichernTaste } from './useSpeichernTaste';
import { useTasten } from './useTasten';
import { useZuSchmal } from './useZuSchmal';

/** Darunter bleibt neben den Leisten zu wenig Platz zum Zeichnen. */
const EDITOR_AB_BREITE = 1180;

const LEER: OrganigrammInhalt = {
  format: 'A3', ausrichtung: 'QUER', titel: 'Organigramm', schriftPt: standardSchrift(blattMasse('A3', 'QUER').f), karten: [], verbindungen: [],
};
const RASTER_MM = { A4: 5, A3: 5, A2: 10, A1: 10 } as const;

interface OrganigrammEditorProps {
  organigramm: Organigramm;
  bausteine: OrganigrammBausteine;
  zurueck: string;
}

export function OrganigrammEditor(props: OrganigrammEditorProps) {
  return <ReactFlowProvider><Editor {...props} /></ReactFlowProvider>;
}

function Editor({ organigramm, bausteine: startBausteine, zurueck }: OrganigrammEditorProps) {
  const start = organigramm.inhalt ?? LEER;
  const eigenerVerlauf = useEditorVerlauf(start, start);
  const toast = useToast();
  const { server, bausteine, bekannt, nachgeladen, speichert, speichern, uebernimmStand, beiKonflikt, konfliktDialog } = useSpeichern(organigramm, startBausteine, eigenerVerlauf, LEER);
  // Nachgeladene Namen gehören nur zur Anzeige. Gespeichert wird das Blatt ohne sie, sie zählen deshalb nie als Änderung.
  const inhalt = useMemo(() => (nachgeladen ? mitStammdaten(eigenerVerlauf.inhalt, bausteine) : eigenerVerlauf.inhalt), [eigenerVerlauf.inhalt, bausteine, nachgeladen]);
  const verlauf = { ...eigenerVerlauf, inhalt };
  const pdf = useOrganigrammPdf();
  const logo = useBlattLogo(server.firma.logoVorhanden);
  const [gemerkteAuswahl, setAuswahl] = useState<Auswahl>(KEINE_AUSWAHL);
  const [optionen, setOptionen] = useState<EditorOptionen>({ raster: false, einrasten: true, untergebeneMitnehmen: true });
  const [markiert, setMarkiert] = useState<ReadonlySet<string>>(KEINE_AUSWAHL.karten);
  const [links, setLinks] = useState(true);
  const [rechts, setRechts] = useState(true);
  const { klappeAuf } = useAbschnitte();
  const [staendeOffen, setStaendeOffen] = useState(false);
  const [stand, setStand] = useState<OrganigrammStandZeile | null>(null);
  const einpassen = useBlattEinpassen(inhalt.format, inhalt.ausrichtung);
  const zuSchmal = useZuSchmal(EDITOR_AB_BREITE);

  // Rückgängig kann Gewähltes verschwinden lassen: nur Vorhandenes zählt.
  const auswahl = useMemo<Auswahl>(() => ({
    karten: new Set(inhalt.karten.filter((k) => gemerkteAuswahl.karten.has(k.id)).map((k) => k.id)),
    linien: new Set(inhalt.verbindungen.filter((v) => gemerkteAuswahl.linien.has(v.id)).map((v) => v.id)),
  }), [inhalt.karten, inhalt.verbindungen, gemerkteAuswahl]);

  const aktionen = useEditorAktionen({
    verlauf, auswahl, setAuswahl, bausteine, firma: server.firma, untergebeneMitnehmen: optionen.untergebeneMitnehmen, sichtMitte: useSichtMitte(),
  });
  const offeneAenderungen = useMemo(() => neuzugaenge(server.aenderungen, inhalt), [server.aenderungen, inhalt]);
  const zuBestaetigen = hinweisText(server.aenderungen) !== null;
  const kannSpeichern = verlauf.ungespeichert || zuBestaetigen;

  useTasten({
    rueckgaengig: verlauf.rueckgaengig, wiederhole: verlauf.wiederhole,
    kopieren: aktionen.kopieren, einfuegen: aktionen.einfuegen, verdoppeln: aktionen.verdoppeln, allesWaehlen: aktionen.allesWaehlen,
    nichtsWaehlen: aktionen.nichtsWaehlen, loeschen: aktionen.loescheAuswahl, ruecke: aktionen.ruecke,
  }, !zuSchmal);

  const ungueltig = useSpeichernTaste(() => { if (kannSpeichern) void speichern(); }, toast.error, !zuSchmal);

  const zeigeAenderungen = () => {
    setLinks(true);
    klappeAuf('Mitarbeiter', 'Abteilungen');
    const ids = betroffeneKarten(inhalt);
    setMarkiert(new Set(ids));
    if (ids.length) einpassen();
  };
  const ablegen = (schluessel: string, ort: { x: number; y: number }, stelleId: string | null) => {
    const eintrag = findeBaustein(bausteine, schluessel);
    if (eintrag) aktionen.einsetzen(eintrag, ort, stelleId);
  };

  if (zuSchmal) {
    return (
      <OrganigrammAnsicht
        inhalt={inhalt} firma={server.firma} zurueck={zurueck} pdfQuelle={{ inhalt }}
        hinweis={`Zum Bearbeiten braucht es ein breiteres Fenster. Zieh es größer oder nimm einen größeren Bildschirm.${verlauf.ungespeichert ? ' Deine ungespeicherten Änderungen bleiben erhalten.' : ''}`}
      />
    );
  }

  return (
    <div className="flex h-dvh min-w-0 flex-col overflow-hidden bg-slate-100">
      <EditorKopf
        zurueck={zurueck} verlauf={verlauf} inhalt={inhalt} speichert={speichert} zuBestaetigen={zuBestaetigen} pdfLaedt={pdf.laedt}
        onBlatt={aktionen.wechsleBlatt} onOrdne={aktionen.ordne} onVorschlag={() => void aktionen.vorschlag()} onStaende={() => setStaendeOffen(true)}
        onPdf={() => void pdf.zeige({ inhalt }, inhalt.titel)} onSpeichern={() => void speichern()}
      />
      <div className="flex min-h-0 flex-1">
        {links
          ? <BausteinLeiste bausteine={bausteine} karten={inhalt.karten} aenderungen={server.aenderungen} onEinsetzen={aktionen.einsetzen} onZuklappen={() => setLinks(false)} />
          : <Klappe text="Bausteine ausklappen" symbol={PanelLeftOpen} seite="border-r" onClick={() => setLinks(true)} />}
        <main className="flex min-w-0 flex-1 flex-col" aria-label="Zeichenfläche">
          <HinweisStreifen aenderungen={hinweisText(offeneAenderungen)} lesbarkeit={inhalt.karten.length ? lesbarkeitsHinweis(inhalt) : null} onZeigen={zeigeAenderungen} />
          <div className="relative min-h-0 flex-1">
            <Zeichenflaeche
              inhalt={inhalt} firma={server.firma} logo={logo} auswahl={auswahl} onAuswahl={setAuswahl}
              bearbeitung={{
                optionen: { ...optionen, raster: optionen.raster ? RASTER_MM[inhalt.format] : null }, umbenennenId: aktionen.umbenennenId, markiert,
                onAendere: verlauf.aendere, onMelde: toast.info, onUmbenennen: aktionen.setUmbenennenId, onUmbenannt: aktionen.umbenannt,
                onDarunter: aktionen.darunter, onAblage: ablegen,
              }}
            />
            {inhalt.karten.length === 0 && <LeererAnfang onVorschlag={() => void aktionen.vorschlag()} />}
          </div>
        </main>
        {rechts
          ? <Eigenschaften verlauf={verlauf} auswahl={auswahl} bausteine={bausteine} aktionen={aktionen} farbe={server.firma.farbe} onUngueltig={ungueltig} onZuklappen={() => setRechts(false)} />
          : <Klappe text="Eigenschaften ausklappen" symbol={PanelRightOpen} seite="border-l" onClick={() => setRechts(true)} />}
      </div>
      <EditorFuss optionen={optionen} onOptionen={setOptionen} onEinpassen={einpassen} />
      <StaendePanel
        offen={staendeOffen} onOffenChange={setStaendeOffen} version={server.version} bekannt={bekannt} ungespeichert={verlauf.ungespeichert} beiKonflikt={beiKonflikt}
        gesperrt={!server.vorhanden ? 'Speichere das Organigramm zuerst.' : verlauf.ungespeichert ? 'Speichere zuerst deine Änderungen. Festgehalten wird das gespeicherte Organigramm.' : null}
        onAnsehen={setStand} onPdf={(s) => void pdf.zeige({ stand: s.id }, `Organigramm Stand ${s.nummer}`)}
        onWiederhergestellt={uebernimmStand}
      />
      <KonfliktDialog {...konfliktDialog} />
      {stand && <StandAnsicht stand={stand} firma={server.firma} onClose={() => setStand(null)} />}
      {pdf.vorschau && <DocumentPreviewModal doc={pdf.vorschau} onClose={pdf.schliesse} isPdf />}
    </div>
  );
}

function Klappe({ text, symbol: Symbol, seite, onClick }: { text: string; symbol: typeof PanelLeftOpen; seite: string; onClick: () => void }) {
  return (
    <div className={`${seite} shrink-0 border-slate-200 bg-white p-1.5`}>
      <button type="button" onClick={onClick} aria-label={text} title={text} className="rounded-lg p-2 text-slate-600 transition-colors hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
        <Symbol className="h-4 w-4" aria-hidden="true" />
      </button>
    </div>
  );
}

/** Leeres Blatt: der schnellste Anfang ist der Vorschlag aus den Stammdaten. */
function LeererAnfang({ onVorschlag }: { onVorschlag: () => void }) {
  return (
    <div className="pointer-events-none absolute inset-0 grid place-items-center">
      <div className="pointer-events-auto max-w-sm rounded-lg border border-slate-200 bg-white p-6 text-center shadow-sm">
        <h2 className="text-base font-semibold text-slate-900">Das Blatt ist noch leer</h2>
        <p className="mt-2 text-sm text-slate-600">Der Vorschlag setzt Geschäftsführung, Abteilungen und Mitarbeiter fertig verbunden aufs Blatt. Oder du ziehst Bausteine von links herüber.</p>
        <Button variant="outline" className="mt-4" onClick={onVorschlag}><LayoutTemplate className="h-4 w-4" aria-hidden="true" />Vorschlag erstellen</Button>
      </div>
    </div>
  );
}
