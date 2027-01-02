import type { ReactNode } from 'react';
import { ArrowDown, ArrowUpDown, ShieldQuestion, X, type LucideIcon } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { cn } from '../../lib/utils';
import { VIELLEICHT_SPAM } from './spamVerdacht';

const TON = {
    warnend: { leiste: 'border-amber-200 bg-amber-50', text: 'text-amber-900', symbol: 'text-amber-700', knopf: 'hover:bg-amber-100' },
    neutral: { leiste: 'border-slate-200 bg-slate-50', text: 'text-slate-700', symbol: 'text-slate-500', knopf: 'hover:bg-slate-200' },
};

/** Schmale Zeile über der Liste, solange sie anders aussieht als gewohnt: was gilt und der Weg zurück. */
function AbweichungsLeiste({ ton, Symbol, text, onZurueck, children }: {
    ton: keyof typeof TON; Symbol: LucideIcon; text: string; onZurueck: () => void; children: ReactNode;
}) {
    return (
        <div className={cn('flex items-center justify-between gap-2 border-b px-3 py-1', TON[ton].leiste)}>
            <p role="status" className={cn('flex min-w-0 items-center gap-1.5 text-xs font-medium', TON[ton].text)}>
                <Symbol aria-hidden="true" className={cn('h-3.5 w-3.5 shrink-0', TON[ton].symbol)} />
                <span className="truncate" title={text} data-kuerzung-erlaubt>{text}</span>
            </p>
            <Button type="button" variant="ghost" size="sm" onClick={onZurueck}
                className={cn('h-7 shrink-0 gap-1 rounded-lg px-2 text-xs text-slate-700 hover:text-slate-900', TON[ton].knopf)}>
                {children}
            </Button>
        </div>
    );
}

/** Filter „Vielleicht Spam“ ist an. */
export function VerdachtFilterLeiste({ onAus }: { onAus: () => void }) {
    return (
        <AbweichungsLeiste ton="warnend" Symbol={ShieldQuestion} text={`Nur E-Mails mit „${VIELLEICHT_SPAM}“`} onZurueck={onAus}>
            <X aria-hidden="true" className="h-3.5 w-3.5" />Alle E-Mails zeigen
        </AbweichungsLeiste>
    );
}

/** Die Reihenfolge ist umgedreht. Sortiert wird nur, was geladen ist: `nurGeladene` sagt das dazu. */
export function AeltesteZuerstLeiste({ nurGeladene, onNeueste }: { nurGeladene?: boolean; onNeueste: () => void }) {
    return (
        <AbweichungsLeiste ton="neutral" Symbol={ArrowUpDown} text={nurGeladene ? 'Älteste der geladenen E-Mails zuerst' : 'Älteste E-Mails zuerst'} onZurueck={onNeueste}>
            <ArrowDown aria-hidden="true" className="h-3.5 w-3.5" />Neueste zuerst
        </AbweichungsLeiste>
    );
}
