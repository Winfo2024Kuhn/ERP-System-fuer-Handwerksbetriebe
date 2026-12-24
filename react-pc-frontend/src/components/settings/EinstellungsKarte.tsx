import type { ComponentProps } from 'react';
import { Button } from '../ui/button';
import { ThemenKarte } from '../themen/ThemenKarte';
import { SectionLoading } from './settingsUi';
import type { Einstellung } from './useEinstellung';
import { useFehlerToast } from './useFehlerToast';

interface EinstellungsKarteProps extends ComponentProps<typeof ThemenKarte> {
    stand: Pick<Einstellung<unknown>, 'laedt' | 'fehler' | 'neuLaden'>;
    /** Felder sperren, solange gespeichert wird. */
    speichert?: boolean;
}

/** {@link ThemenKarte} einer Einstellung vom Server: Laden, Ladefehler mit „Neu laden“, sonst Felder und Fuß. */
export function EinstellungsKarte({ stand, speichert = false, fuss, children, ...karte }: EinstellungsKarteProps) {
    useFehlerToast(stand.fehler);
    const bereit = !stand.laedt && !stand.fehler;
    return (
        <ThemenKarte {...karte} fuss={bereit && fuss}>
            {stand.laedt ? <SectionLoading /> : stand.fehler ? <LadeFehler text={stand.fehler} onNeuLaden={stand.neuLaden} /> : (
                <fieldset disabled={speichert} aria-label={karte.titel} className="min-w-0 space-y-4">{children}</fieldset>
            )}
        </ThemenKarte>
    );
}

/** Kasten statt der Felder, wenn eine Einstellung nicht geladen werden konnte. */
export function LadeFehler({ text, onNeuLaden }: { text: string; onNeuLaden: () => void }) {
    return (
        <div role="alert" className="flex flex-wrap items-center gap-3 rounded-lg border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">
            {text}
            <Button variant="outline" size="sm" onClick={onNeuLaden}>Neu laden</Button>
        </div>
    );
}
