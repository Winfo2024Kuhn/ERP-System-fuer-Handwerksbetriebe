import { Loader2 } from 'lucide-react';
import { useId } from 'react';
import { Button } from '../../components/ui/button';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';

export interface Konflikt {
  /** Satz vom Server, was passiert ist. */
  meldung: string;
  kannUeberschreiben: boolean;
}

interface KonfliktDialogProps {
  konflikt: Konflikt | null;
  /** Solange geladen wird, bleibt der Dialog offen und gesperrt. */
  laedtNeu: boolean;
  onUeberschreiben: () => void;
  onNeuLaden: () => void;
  onWeiter: () => void;
}

/** Jemand anderes hat zuerst gespeichert: eigenen Stand speichern, neu laden oder erst einmal weiterarbeiten. */
export function KonfliktDialog({ konflikt, laedtNeu, onUeberschreiben, onNeuLaden, onWeiter }: KonfliktDialogProps) {
  const id = useId();
  return (
    <Dialog open={konflikt !== null} onOpenChange={(offen) => { if (!offen && !laedtNeu) onWeiter(); }} aria-labelledby={id} className="w-full max-w-lg">
      {konflikt && (
        <DialogContent>
          <DialogHeader><DialogTitle id={id} className="pr-10">Inzwischen geändert</DialogTitle></DialogHeader>
          <div className="space-y-3 text-sm text-slate-700">
            <p>{konflikt.meldung}</p>
            {konflikt.kannUeberschreiben && (
              <p><strong className="font-semibold text-slate-900">Meinen Stand speichern</strong> ersetzt das gespeicherte Organigramm durch deins. Der andere Stand bleibt unter „Stände“ erhalten.</p>
            )}
            <p><strong className="font-semibold text-slate-900">Neu laden</strong> holt das gespeicherte Organigramm und verwirft deine ungespeicherten Änderungen.</p>
          </div>
          <DialogFooter className="mt-2 gap-2 sm:space-x-0">
            <Button variant="outline" onClick={onWeiter} disabled={laedtNeu} autoFocus>Weiter bearbeiten</Button>
            <Button variant={konflikt.kannUeberschreiben ? 'outline' : 'default'} onClick={onNeuLaden} disabled={laedtNeu} aria-busy={laedtNeu}>
              {laedtNeu && <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />}Neu laden
            </Button>
            {konflikt.kannUeberschreiben && <Button onClick={onUeberschreiben} disabled={laedtNeu}>Meinen Stand speichern</Button>}
          </DialogFooter>
        </DialogContent>
      )}
    </Dialog>
  );
}
