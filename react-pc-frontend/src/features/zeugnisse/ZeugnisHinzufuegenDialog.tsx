import { useId, useState } from 'react';
import { Loader2, Plus } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { StatusChip } from '../../components/ui/status-chip';
import { SuchFeld } from '../../components/ui/such-feld';
import { useToast } from '../../components/ui/toast';
import { useNachladeListe } from '../../hooks/useNachladeListe';
import { fehlerText } from '../../lib/apiFehler';
import { ListenStand } from './ListenStand';
import { fuegeTeilZumProjektHinzu, SUCHE_AB, SUCHE_BIS, sucheZeugnisse } from './zeugnisApi';
import { angabenText } from './zeugnisTexte';
import type { Suchtreffer } from './zeugnisTypen';

/** Ein vorhandenes Zeugnis suchen und von Hand zum Projekt hinzufügen, z. B. für Lagerware. */
export function ZeugnisHinzufuegenDialog({ projektId, onHinzugefuegt, onSchliessen }: { projektId: number; onHinzugefuegt: () => void; onSchliessen: () => void }) {
    const id = useId();
    const toast = useToast();
    const [suche, setSuche] = useState('');
    const [laeuft, setLaeuft] = useState<number | null>(null);
    const begriff = suche.trim();
    const sucht = begriff.length >= SUCHE_AB;
    const liste = useNachladeListe(sucht ? `${projektId}|${begriff}` : null, (seite, signal) => sucheZeugnisse(begriff, projektId, seite, signal), toast.error, t => t.zeugnis.teilId);

    const fuegeHinzu = async (treffer: Suchtreffer) => {
        const { teilId, material } = treffer.zeugnis;
        setLaeuft(teilId);
        try {
            await fuegeTeilZumProjektHinzu(projektId, teilId);
            liste.ersetze({ ...treffer, schonImProjekt: true });
            toast.success(`Zeugnis „${material}“ hinzugefügt.`);
            onHinzugefuegt();
        } catch (err) {
            toast.error(fehlerText(err, 'Das Zeugnis konnte nicht hinzugefügt werden.'));
        } finally {
            setLaeuft(null);
        }
    };

    return (
        <Dialog open onOpenChange={offen => { if (!offen) onSchliessen(); }} aria-labelledby={`${id}-titel`} className="w-full max-w-2xl">
            <DialogContent>
                <DialogHeader className="pr-8">
                    <DialogTitle id={`${id}-titel`}>Zeugnis hinzufügen</DialogTitle>
                    <DialogDescription>Für Lagerware und Reststücke. Such nach Charge, Werkstoff, Abmessung oder Lieferant.</DialogDescription>
                </DialogHeader>
                <SuchFeld wert={suche} onSuche={setSuche} beschriftung="Zeugnis suchen" platzhalter="z. B. 123456 oder S235JR" maxLaenge={SUCHE_BIS} />
                <div className="-m-1 min-h-64 flex-1 overflow-y-auto p-1">
                    {sucht ? (
                        <ListenStand liste={liste} leer={<p className="py-6 text-center text-sm text-slate-500">Kein Zeugnis gefunden.</p>}>
                            <ul aria-label="Gefundene Zeugnisse" className="divide-y divide-slate-100 rounded-lg border border-slate-200">
                                {liste.eintraege.map(treffer => {
                                    const z = treffer.zeugnis;
                                    return (
                                        <li key={z.teilId} className="flex items-center justify-between gap-4 px-3 py-2 text-sm">
                                            <div className="min-w-0 break-words">
                                                <p className="font-medium text-slate-900">{z.material}</p>
                                                <p className="text-slate-600">{[angabenText({ ...z, menge: null, einheit: null }), z.lieferantName].filter(Boolean).join(' · ')}</p>
                                            </div>
                                            {treffer.schonImProjekt ? <StatusChip art="neutral">Schon im Projekt</StatusChip> : (
                                                <Button type="button" variant="outline" size="sm" className="shrink-0" disabled={laeuft !== null}
                                                    onClick={() => void fuegeHinzu(treffer)} aria-label={`Zeugnis „${z.material}“ hinzufügen`}>
                                                    {laeuft === z.teilId ? <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" /> : <Plus className="h-4 w-4" aria-hidden="true" />}
                                                    Hinzufügen
                                                </Button>
                                            )}
                                        </li>
                                    );
                                })}
                            </ul>
                        </ListenStand>
                    ) : <p className="py-6 text-center text-sm text-slate-500">Gib mindestens {SUCHE_AB} Zeichen ein.</p>}
                </div>
                <DialogFooter><Button type="button" variant="outline" onClick={onSchliessen}>Schließen</Button></DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
