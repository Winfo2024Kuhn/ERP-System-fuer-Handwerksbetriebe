import { RefreshCw } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { HintergrundInfo } from '../../components/ui/info-button';
import { cn } from '../../lib/utils';
import { usePostfachSync } from './usePostfachSync';

/** „Synchronisieren“ über der Mail-Liste: fragt alle Postfächer sofort ab, in jedem Ordner. */
export function EmailSyncLeiste({ onSynchronisiert }: { onSynchronisiert: () => void }) {
    const { laeuft, ansage, synchronisieren } = usePostfachSync(onSynchronisiert);
    return (
        <div className="flex items-center gap-2 border-b border-slate-200 px-3 py-2">
            <Button type="button" variant="outline" size="sm" disabled={laeuft} onClick={() => { void synchronisieren(); }}
                // Gesperrt voll deckend: „Wird synchronisiert …“ steht bis zu 25 s da und muss gut lesbar sein.
                className="min-w-0 flex-1 rounded-lg font-medium disabled:border-slate-200 disabled:bg-slate-50 disabled:text-slate-600 disabled:opacity-100">
                <RefreshCw aria-hidden="true" className={cn('h-4 w-4 shrink-0', laeuft && 'motion-safe:animate-spin')} />
                {laeuft ? 'Wird synchronisiert …' : 'Synchronisieren'}
            </Button>
            <HintergrundInfo titel="Synchronisierung"
                hintergrund="Das Programm fragt deine E-Mail-Postfächer sofort nach neuen Nachrichten. Automatisch passiert das ungefähr jede Minute."
                wirkung="Neue E-Mails erscheinen gleich in der Liste und werden wie gewohnt eingeordnet. Auf dem Mail-Server wird dabei nichts gelöscht." />
            <span role="status" data-testid="sync-ansage" className="sr-only">{ansage}</span>
        </div>
    );
}
