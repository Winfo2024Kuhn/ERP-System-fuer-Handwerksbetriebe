import { RefreshCw } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { cn } from '../../lib/utils';
import { usePostfachAbruf } from './usePostfachAbruf';

/** „E-Mails abrufen“ neben der Suche: fragt alle Postfächer sofort ab, in jedem Ordner. Erklärt wird er im (i) des Ordners. */
export function EmailAbrufKnopf({ onAbgerufen }: { onAbgerufen: () => void }) {
    const { laeuft, ansage, abrufen } = usePostfachAbruf(onAbgerufen);
    const name = laeuft ? 'E-Mails werden abgerufen …' : 'E-Mails abrufen';
    return (
        <>
            <Button type="button" variant="outline" disabled={laeuft} aria-label={name} title={name} onClick={() => { void abrufen(); }}
                // Gesperrt voll deckend: Das drehende Symbol steht bis zu 25 s da und muss gut sichtbar sein.
                className="h-9 w-9 shrink-0 border-slate-200 p-0 text-slate-600 hover:text-rose-700 disabled:bg-slate-50 disabled:opacity-100">
                <RefreshCw aria-hidden="true" className={cn('h-4 w-4', laeuft && 'motion-safe:animate-spin')} />
            </Button>
            <span role="status" data-testid="abruf-ansage" className="sr-only">{ansage}</span>
        </>
    );
}
