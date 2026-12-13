import { ShieldQuestion, X } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { VIELLEICHT_SPAM } from './spamVerdacht';

const KNOPF_NAME = `Nur „${VIELLEICHT_SPAM}“ zeigen`;

/** Knopf in der Filterzeile des Posteingangs: zeigt nur noch Mails mit „Vielleicht Spam“. */
export function VerdachtFilterKnopf({ onAn }: { onAn: () => void }) {
    return (
        <button type="button" onClick={onAn} title={KNOPF_NAME} aria-label={KNOPF_NAME}
            className="flex shrink-0 items-center gap-1 rounded px-2 py-1 text-xs font-medium text-slate-500 transition-colors cursor-pointer hover:bg-amber-50 hover:text-amber-800 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500">
            <ShieldQuestion aria-hidden="true" className="h-3.5 w-3.5" />
            {VIELLEICHT_SPAM}
        </button>
    );
}

/** Zeile über der Liste, solange der Filter an ist: was gezeigt wird und der Weg zurück zu allen Mails. */
export function VerdachtFilterLeiste({ onAus }: { onAus: () => void }) {
    return (
        <div className="flex items-center justify-between gap-2 border-b border-amber-200 bg-amber-50 px-3 py-1.5">
            <p role="status" className="flex min-w-0 items-center gap-1.5 text-xs font-medium text-amber-900">
                <ShieldQuestion aria-hidden="true" className="h-3.5 w-3.5 shrink-0 text-amber-700" />
                Nur E-Mails mit „{VIELLEICHT_SPAM}“
            </p>
            <Button type="button" variant="ghost" size="sm" onClick={onAus}
                className="h-7 shrink-0 gap-1 rounded-lg px-2 text-xs text-slate-700 hover:bg-amber-100 hover:text-slate-900">
                <X aria-hidden="true" className="h-3.5 w-3.5" />Alle E-Mails zeigen
            </Button>
        </div>
    );
}
