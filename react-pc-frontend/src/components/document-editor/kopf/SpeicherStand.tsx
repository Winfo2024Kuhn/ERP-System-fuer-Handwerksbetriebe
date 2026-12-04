import { Check, Save } from 'lucide-react';
import { Button } from '../../ui/button';

interface SpeicherStandProps {
    saving: boolean;
    hasUnsavedChanges: boolean;
    onSave: () => void;
}

/**
 * Zeigt, ob alles gespeichert ist. Der Editor speichert von selbst; der Knopf
 * „Speichern“ erscheint nur, solange etwas offen ist (Strg+S geht immer).
 */
export function SpeicherStand({ saving, hasUnsavedChanges, onSave }: SpeicherStandProps) {
    if (saving) {
        return (
            <span className="inline-flex items-center gap-1.5 text-[11px] text-slate-500" role="status">
                <span className="w-3 h-3 border-2 border-slate-300 border-t-rose-500 rounded-full motion-safe:animate-spin" aria-hidden="true" />
                Speichert …
            </span>
        );
    }
    if (!hasUnsavedChanges) {
        return (
            <span className="inline-flex items-center gap-1 text-[11px] text-slate-400" title="Alle Änderungen sind gespeichert">
                <Check className="w-3.5 h-3.5" aria-hidden="true" />
                <span className="sr-only xl:not-sr-only">Gespeichert</span>
            </span>
        );
    }
    return (
        <span className="inline-flex items-center gap-1">
            <span className="inline-flex items-center gap-1 text-[11px] text-amber-700">
                <span className="w-1.5 h-1.5 bg-amber-400 rounded-full" aria-hidden="true" />
                Ungespeichert
            </span>
            <Button variant="ghost" size="sm" onClick={onSave} title="Speichern (Strg+S)"
                className="h-7 px-2 text-[11px] gap-1 rounded-md text-slate-600 hover:text-slate-900">
                <Save className="w-3 h-3" aria-hidden="true" />
                Speichern
            </Button>
        </span>
    );
}
