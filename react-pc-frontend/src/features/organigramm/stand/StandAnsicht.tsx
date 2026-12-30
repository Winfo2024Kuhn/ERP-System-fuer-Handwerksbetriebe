import { Loader2 } from 'lucide-react';
import { useId } from 'react';
import { Button } from '../../../components/ui/button';
import { Dialog } from '../../../components/ui/dialog';
import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { formatDatumUhrzeit } from '../../../lib/datum';
import { BlattAnsicht } from '../blatt/BlattAnsicht';
import { ladeStand } from '../organigrammApi';
import type { OrganigrammFirma, OrganigrammStandZeile } from '../typen';

/** Zeigt einen festgehaltenen Stand mit den Namen von damals. */
export function StandAnsicht({ stand, firma, onClose }: { stand: OrganigrammStandZeile; firma: OrganigrammFirma; onClose: () => void }) {
  const toast = useToast();
  const titelId = useId();
  const { daten, fehler, neuLaden } = useGeladeneDaten(String(stand.id), (signal) => ladeStand(stand.id, signal), toast.error);
  const titel = `Stand ${stand.nummer} vom ${formatDatumUhrzeit(stand.erstelltAm)}`;
  return (
    <Dialog open onOpenChange={(offen) => { if (!offen) onClose(); }} aria-labelledby={titelId} className="max-w-6xl">
      <div className="p-6">
        <h2 id={titelId} className="pr-10 text-lg font-semibold text-slate-900">{titel}</h2>
        {stand.notiz && <p className="mt-1 text-sm text-slate-500">{stand.notiz}</p>}
        <div className="mt-4 max-h-[75vh] overflow-auto bg-slate-100 p-4">
          {daten ? <BlattAnsicht inhalt={daten.inhalt} firma={firma} datum={stand.erstelltAm} beschriftung={titel} />
            : fehler ? <p className="py-16 text-center text-sm text-slate-700">{fehler} <Button variant="ghost" size="sm" onClick={neuLaden}>Neu laden</Button></p>
              : <p role="status" className="flex items-center justify-center gap-2 py-16 text-sm text-slate-500"><Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />Stand wird geladen …</p>}
        </div>
      </div>
    </Dialog>
  );
}
