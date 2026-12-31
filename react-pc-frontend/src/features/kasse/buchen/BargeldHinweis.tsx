import { useState } from 'react';
import { Landmark, TriangleAlert, Wallet } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import type { BargeldLuecke } from '../bargeld';
import type { BewegungsArt } from './bewegungen';
import { GeldbewegungDialog } from './GeldbewegungDialog';

/** Reicht das Bargeld nicht: wie viel fehlt und die zwei Wege, wie es wirklich in die Kasse kam. */
export function BargeldHinweis({ luecke, onAufgefuellt }: { luecke: BargeldLuecke; onAufgefuellt: () => void }) {
    const [art, setArt] = useState<BewegungsArt | null>(null);
    return (
        <div className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">
            <p className="flex gap-2 font-medium"><TriangleAlert className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />{luecke.text}</p>
            <p className="mt-1">Hast du eigenes Geld eingelegt oder welches von der Bank geholt? Dann trag das zuerst ein.</p>
            <div className="mt-2 flex flex-wrap gap-2">
                <Button type="button" size="sm" variant="outline" className="max-sm:min-h-11" onClick={() => setArt('EIGENES_GELD_EINGELEGT')}>
                    <Wallet className="h-4 w-4" aria-hidden="true" />Eigenes Geld einlegen
                </Button>
                <Button type="button" size="sm" variant="outline" className="max-sm:min-h-11" onClick={() => setArt('VON_BANK_GEHOLT')}>
                    <Landmark className="h-4 w-4" aria-hidden="true" />Geld von der Bank holen
                </Button>
            </div>
            {art && <GeldbewegungDialog art={art} betrag={luecke.fehlt} onClose={() => setArt(null)} onGebucht={() => { setArt(null); onAufgefuellt(); }} />}
        </div>
    );
}
