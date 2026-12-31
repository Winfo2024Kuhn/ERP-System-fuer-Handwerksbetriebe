import { useId } from 'react';
import { Button } from '../../components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { useToast } from '../../components/ui/toast';
import { useNachladeListe } from '../../hooks/useNachladeListe';
import { ListenStand } from './ListenStand';
import { ladeOffene } from './zeugnisApi';
import { ZeugnisZeile } from './ZeugnisZeile';
import { ZuordnungInfo } from './ZuordnungInfo';

/** Alle Zeugnisse eines Projekts, zu denen noch eine Position fehlt: mit Vorschlag, ohne Treffer oder nur mit Lieferschein. Jede Zuordnung wird sofort gespeichert. */
export function OffeneVorschlaegeDialog({ projektId, onGeaendert, onSchliessen }: { projektId: number; onGeaendert: () => void; onSchliessen: () => void }) {
    const id = useId();
    const toast = useToast();
    const liste = useNachladeListe(`offen:${projektId}`, (seite, signal) => ladeOffene(projektId, seite, signal), toast.error, v => v.zeile.id);
    return (
        <Dialog open onOpenChange={offen => { if (!offen) onSchliessen(); }} aria-labelledby={`${id}-titel`} className="w-full max-w-2xl">
            <DialogContent>
                <DialogHeader className="pr-8">
                    <div className="flex items-center gap-1.5">
                        <DialogTitle id={`${id}-titel`}>Zeugnisse zuordnen</DialogTitle>
                        <ZuordnungInfo />
                    </div>
                    <DialogDescription>Wähl zu jedem Zeugnis die passende Position. Danach steht es beim richtigen Projekt.</DialogDescription>
                </DialogHeader>
                <div className="-m-1 min-h-32 flex-1 overflow-y-auto p-1">
                    <ListenStand liste={liste} leer={<p className="py-6 text-center text-sm text-slate-500">Alles zugeordnet.</p>}>
                        <ul className="space-y-3">
                            {liste.eintraege.map(v => (
                                <li key={v.zeile.id} className="rounded-lg border border-slate-200 p-4">
                                    <p className="mb-1 text-xs text-slate-500">{v.lieferantName}</p>
                                    <ZeugnisZeile zeile={v.zeile} darfBearbeiten wartet onGeaendert={zeile => { liste.ersetze({ ...v, zeile }); onGeaendert(); }} />
                                </li>
                            ))}
                        </ul>
                    </ListenStand>
                </div>
                <DialogFooter><Button type="button" variant="outline" onClick={onSchliessen}>Schließen</Button></DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
