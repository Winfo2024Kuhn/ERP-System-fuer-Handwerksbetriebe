import { useId, useState } from 'react';
import { Button } from '../../../../components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../../../components/ui/dialog';
import { LadenOderFehler } from '../../../../components/ui/laden-oder-fehler';
import { formatDatum } from '../../../../lib/datum';
import { kannBerichtigen } from '../ergebnis';
import { lieferscheinName } from '../stand';
import { KontrolleBerichtigenInfo } from '../wareneingangInfos';
import type { LieferungsZeile, Nachweis } from '../wareneingangTypen';
import { KontrolleBerichtigenDialog } from './KontrolleBerichtigenDialog';
import { MangelKlaerenDialog } from './MangelKlaerenDialog';
import { NachweisInhalt } from './NachweisInhalt';
import { useNachweis } from './useNachweis';

interface Props {
    id: number;
    /** Im Projekt: nur dessen Positionen. */
    projektId?: number;
    /** Stand hat sich geändert, z. B. nach dem Klären. */
    onGeaendert: (lieferung: LieferungsZeile) => void;
    onSchliessen: () => void;
}

function unterzeile({ lieferung, bestellung }: Nachweis): string {
    const am = formatDatum(bestellung?.datum);
    return [
        lieferung.lieferantName,
        bestellung && `Bestellung ${bestellung.nummer || 'ohne Nummer'}${am && ` vom ${am}`}`,
        lieferung.projekte.length > 0 && `${lieferung.projekte.length === 1 ? 'Projekt' : 'Projekte'} ${lieferung.projekte.map(p => p.name).join(', ')}`,
    ].filter(Boolean).join(' · ');
}

/** Fenster zu einer Lieferung, in Bestellungen und im Projekt dasselbe. */
export function LieferungFenster({ id, projektId, onGeaendert, onSchliessen }: Props) {
    const titelId = useId();
    const { nachweis, laedt, fehler, neuLaden, klaere, berichtige } = useNachweis(id, projektId, onGeaendert);
    const [offen, setOffen] = useState<'klaeren' | 'berichtigen' | null>(null);
    const zu = () => setOffen(null);

    return (
        <Dialog open onOpenChange={auf => { if (!auf) onSchliessen(); }} aria-labelledby={titelId} className="w-full max-w-5xl">
            <DialogContent>
                <DialogHeader className="pr-10">
                    <DialogTitle id={titelId}>{nachweis ? lieferscheinName(nachweis.lieferung) : 'Lieferung'}</DialogTitle>
                    {nachweis && <DialogDescription className="[overflow-wrap:anywhere]">{unterzeile(nachweis)}</DialogDescription>}
                </DialogHeader>
                <div className="-mx-1 min-h-0 flex-1 overflow-y-auto px-1 pb-1">
                    {nachweis ? <NachweisInhalt nachweis={nachweis} onKlaeren={() => setOffen('klaeren')} />
                        : <LadenOderFehler text="Lieferung wird geladen …" fehler={fehler} onErneut={neuLaden} />}
                </div>
                <DialogFooter className="items-center border-t border-slate-100 pt-4 sm:justify-between">
                    <div className="flex items-center gap-1">
                        {nachweis && kannBerichtigen(nachweis) && (
                            <>
                                <Button type="button" variant="outline" onClick={() => setOffen('berichtigen')}>Kontrolle berichtigen</Button>
                                <KontrolleBerichtigenInfo />
                            </>
                        )}
                    </div>
                    <Button type="button" variant="secondary" onClick={onSchliessen}>Schließen</Button>
                </DialogFooter>
            </DialogContent>
            {nachweis && offen === 'klaeren' && <MangelKlaerenDialog nachweis={nachweis} onSpeichern={klaere} onSchliessen={zu} />}
            {nachweis && offen === 'berichtigen' && <KontrolleBerichtigenDialog nachweis={nachweis} laedt={laedt} onSpeichern={berichtige} onSchliessen={zu} />}
        </Dialog>
    );
}
