import { Eye, FileText, History, Loader2, RotateCcw } from 'lucide-react';
import { useState } from 'react';
import { Button } from '../../../components/ui/button';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { Input } from '../../../components/ui/input';
import { MehrLadenLeiste } from '../../../components/ui/mehr-laden-leiste';
import { SeitenPanel } from '../../../components/ui/seiten-panel';
import { useToast } from '../../../components/ui/toast';
import { useNachladeListe } from '../../../hooks/useNachladeListe';
import { fehlerText } from '../../../lib/apiFehler';
import { formatDatumUhrzeit } from '../../../lib/datum';
import { halteStandFest, ladeStaende, stelleStandWiederHer } from '../organigrammApi';
import type { BekannteIds, Organigramm, OrganigrammStandZeile } from '../typen';

interface StaendePanelProps {
  offen: boolean;
  onOffenChange: (offen: boolean) => void;
  version: number;
  bekannt: BekannteIds;
  /** Warum gerade kein Stand festgehalten werden kann; null = es geht. */
  gesperrt: string | null;
  ungespeichert: boolean;
  onAnsehen: (stand: OrganigrammStandZeile) => void;
  onPdf: (stand: OrganigrammStandZeile) => void;
  onWiederhergestellt: (organigramm: Organigramm) => void;
  /** Zeigt den Dialog zu „inzwischen geändert“; false = anderer Fehler. */
  beiKonflikt: (err: unknown) => boolean;
}

const blattText = (s: OrganigrammStandZeile) => `${s.format} ${s.ausrichtung === 'QUER' ? 'quer' : 'hoch'}, ${s.anzahlKarten} ${s.anzahlKarten === 1 ? 'Karte' : 'Karten'}`;

/** Festgehaltene Stände: neuen festhalten, alte ansehen, drucken oder wiederherstellen. */
export function StaendePanel({ offen, onOffenChange, version, bekannt, gesperrt, ungespeichert, onAnsehen, onPdf, onWiederhergestellt, beiKonflikt }: StaendePanelProps) {
  const toast = useToast();
  const confirm = useConfirm();
  const [notiz, setNotiz] = useState('');
  const [haeltFest, setHaeltFest] = useState(false);
  const [stelltHer, setStelltHer] = useState<number | null>(null);
  const liste = useNachladeListe<OrganigrammStandZeile>(offen ? 'staende' : null, ladeStaende, toast.error);

  const festhalten = async () => {
    setHaeltFest(true);
    try {
      const stand = await halteStandFest(notiz);
      setNotiz('');
      toast.success(`Stand ${stand.nummer} festgehalten.`);
      liste.neuLaden();
    } catch (err) {
      toast.error(fehlerText(err, 'Der Stand konnte nicht festgehalten werden.'));
    } finally {
      setHaeltFest(false);
    }
  };

  const wiederherstellen = async (stand: OrganigrammStandZeile) => {
    if (!await confirm({
      title: `Stand ${stand.nummer} wiederherstellen`, variant: 'warning', standardFokus: 'abbrechen', confirmLabel: 'Wiederherstellen',
      message: `Das Organigramm wird durch den Stand vom ${formatDatumUhrzeit(stand.erstelltAm)} ersetzt. Der gespeicherte Stand von jetzt wird vorher festgehalten.${ungespeichert ? '\n\nDeine ungespeicherten Änderungen gehen dabei verloren.' : ''}`,
    })) return;
    setStelltHer(stand.id);
    try {
      onWiederhergestellt(await stelleStandWiederHer(stand.id, version, bekannt));
      toast.success(`Stand ${stand.nummer} wiederhergestellt.`);
      onOffenChange(false);
    } catch (err) {
      if (beiKonflikt(err)) onOffenChange(false);
      else toast.error(fehlerText(err, 'Der Stand konnte nicht wiederhergestellt werden.'));
    } finally {
      setStelltHer(null);
    }
  };

  return (
    <SeitenPanel offen={offen} onOffenChange={onOffenChange} titel="Stände">
      <section aria-label="Stand festhalten" className="rounded-lg border border-slate-200 bg-slate-50 p-4">
        <div className="flex items-center gap-1.5">
          <label htmlFor="org-stand-notiz" className="text-sm font-semibold text-slate-900">Stand festhalten</label>
          <HintergrundInfo
            titel="Stand festhalten" hintergrund="Das gespeicherte Organigramm wird mit den heutigen Namen und Positionen abgelegt."
            wirkung="Der Stand ändert sich nie. Beim Wiederherstellen wird vorher der aktuelle Stand gesichert, es geht nichts verloren."
          />
        </div>
        <div className="mt-2 flex gap-2">
          <Input id="org-stand-notiz" value={notiz} maxLength={200} onChange={(e) => setNotiz(e.target.value)} placeholder="Notiz, zum Beispiel Aushang Januar" disabled={!!gesperrt || haeltFest} />
          <Button onClick={() => void festhalten()} disabled={!!gesperrt || haeltFest} title={gesperrt ?? undefined} aria-busy={haeltFest}>
            {haeltFest && <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />}Festhalten
          </Button>
        </div>
        {gesperrt && <p className="mt-2 text-sm text-slate-600">{gesperrt}</p>}
      </section>

      <h3 className="mt-6 text-sm font-semibold text-slate-900">Festgehaltene Stände</h3>
      {liste.laedt && liste.eintraege.length === 0 && (
        <div className="mt-3 space-y-2" aria-label="Stände werden geladen" role="status">
          {[0, 1, 2].map((i) => <div key={i} className="h-20 rounded-lg bg-slate-100 motion-safe:animate-pulse" />)}
        </div>
      )}
      {liste.fehler && liste.eintraege.length === 0 && (
        <div className="mt-3 text-sm text-slate-700">{liste.fehler} <Button variant="ghost" size="sm" onClick={liste.neuLaden}>Neu laden</Button></div>
      )}
      {!liste.laedt && !liste.fehler && liste.eintraege.length === 0 && (
        <p className="mt-3 flex items-center gap-2 text-sm text-slate-500"><History className="h-4 w-4" aria-hidden="true" />Noch kein Stand festgehalten.</p>
      )}
      <ul className="mt-3 divide-y divide-slate-200">
        {liste.eintraege.map((stand) => (
          <li key={stand.id} className="py-3" aria-label={`Stand ${stand.nummer}`}>
            <p className="text-sm font-medium text-slate-900">Stand {stand.nummer} vom {formatDatumUhrzeit(stand.erstelltAm)}</p>
            {stand.notiz && <p className="mt-0.5 break-words text-sm text-slate-700">{stand.notiz}</p>}
            <p className="mt-0.5 text-sm text-slate-500">{blattText(stand)}{stand.erstelltVon ? `, von ${stand.erstelltVon}` : ''}</p>
            <div className="mt-2 flex flex-wrap gap-2">
              <Button variant="secondary" size="sm" onClick={() => onAnsehen(stand)}><Eye className="h-4 w-4" aria-hidden="true" />Ansehen</Button>
              <Button variant="secondary" size="sm" onClick={() => onPdf(stand)}><FileText className="h-4 w-4" aria-hidden="true" />PDF</Button>
              <Button variant="secondary" size="sm" onClick={() => void wiederherstellen(stand)} disabled={stelltHer !== null}>
                {stelltHer === stand.id ? <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" /> : <RotateCcw className="h-4 w-4" aria-hidden="true" />}Wiederherstellen
              </Button>
            </div>
          </li>
        ))}
      </ul>
      {liste.gesamt > 0 && <MehrLadenLeiste className="mt-3" angezeigt={liste.eintraege.length} gesamt={liste.gesamt} laedtMehr={liste.laedtMehr} onMehrLaden={liste.mehrLaden} />}
    </SeitenPanel>
  );
}
