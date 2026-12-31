import { Button } from '../../../components/ui/button';

/** Schon erkannte Angabe als ruhige Zeile; „Wechseln“ öffnet die Auswahl. */
export function ErkannteZeile({ text, wechselnText, onWechseln }: { text: string; wechselnText?: string; onWechseln: (() => void) | null }) {
    return (
        <div className="flex min-h-11 items-center justify-between gap-3 rounded-lg border border-slate-200 bg-slate-50 py-1.5 pl-3 pr-1.5">
            <span className="min-w-0 text-sm font-medium text-slate-900">{text}</span>
            {onWechseln && <Button type="button" variant="ghost" size="sm" aria-label={wechselnText} onClick={onWechseln} className="max-lg:min-h-11">Wechseln</Button>}
        </div>
    );
}
