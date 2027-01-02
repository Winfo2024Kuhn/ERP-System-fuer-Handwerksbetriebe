import { Loader2, PenLine } from 'lucide-react';
import { Button } from '../ui/button';

interface Props {
    /** Was gerade läuft, z. B. „Analysiere Datei mit KI …“. */
    text: string;
    /** Nicht länger warten und die Felder gleich zeigen. */
    onSelbst?: () => void;
}

/** Platzhalter der Angaben, solange die Datei gelesen wird. Warten muss niemand. */
export function LeseAnzeige({ text, onSelbst }: Props) {
    return (
        <div className="space-y-6">
            <div role="status" className="flex items-start gap-3 rounded-lg border border-slate-200 bg-slate-50 p-4">
                <Loader2 className="mt-0.5 h-5 w-5 shrink-0 text-rose-600 motion-safe:animate-spin" aria-hidden="true" />
                <div>
                    <p className="text-base font-semibold text-slate-900">{text}</p>
                    <p className="mt-0.5 text-sm text-slate-700">Das dauert ein paar Sekunden.</p>
                </div>
            </div>
            <div aria-hidden="true" className="space-y-5 motion-safe:animate-pulse">
                {['w-1/2', 'w-2/3', 'w-1/3'].map((breite) => (
                    <div key={breite} className="space-y-2">
                        <div className="h-3 w-28 rounded bg-slate-200" />
                        <div className={`h-9 rounded bg-slate-100 ${breite}`} />
                    </div>
                ))}
            </div>
            {onSelbst && <Button type="button" variant="outline" className="min-h-11 lg:min-h-10" onClick={onSelbst}><PenLine className="h-4 w-4" aria-hidden="true" />Angaben selbst eintragen</Button>}
        </div>
    );
}
