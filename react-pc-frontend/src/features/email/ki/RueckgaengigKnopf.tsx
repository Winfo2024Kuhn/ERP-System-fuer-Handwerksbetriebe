import { Undo2 } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { cn } from '../../../lib/utils';

interface RueckgaengigKnopfProps {
    /** `null`: Es gibt nichts zurückzunehmen, der Knopf fehlt. */
    onKlick: (() => void) | null;
    disabled?: boolean;
    /** Teilt sich die Zeile mit der Formatleiste: Auf schmalen Bildschirmen bleibt nur das Symbol. */
    schmal?: boolean;
}

/** Holt den Text vor der letzten KI-Änderung zurück, solange sie unverändert im Feld steht. */
export function RueckgaengigKnopf({ onKlick, disabled, schmal }: RueckgaengigKnopfProps) {
    if (!onKlick) return null;
    return (
        <Button
            type="button" variant="ghost" size="sm" onClick={onKlick} disabled={disabled}
            title="Text vor der KI-Änderung zurückholen" aria-label="Rückgängig"
            className="-my-1 shrink-0 gap-1.5 px-2 py-1 text-xs text-slate-700 hover:bg-slate-200"
        >
            <Undo2 aria-hidden="true" className="h-4 w-4" />
            <span className={cn(schmal && 'hidden 2xl:inline')}>Rückgängig</span>
        </Button>
    );
}
