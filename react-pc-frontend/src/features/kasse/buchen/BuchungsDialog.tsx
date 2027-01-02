import { useId, type FormEvent, type ReactNode } from 'react';
import { ArrowRight, Loader2 } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { Dialog, DialogTitle } from '../../../components/ui/dialog';
import { formatEur } from '../../../lib/dezimalZahl';
import { cn } from '../../../lib/utils';
import { HANDY_VOLLBILD } from '../../../components/ui/fensterMasse';
import { useVerwerfenFrage } from '../../../hooks/useVerwerfenFrage';
import { WechselSperre } from '../../../components/WechselSperre';

interface Props {
    titel: string;
    untertitel?: string;
    /** Info-Knopf neben dem Titel. */
    info?: ReactNode;
    /** Bestand nach der Buchung; `null`, solange der Betrag fehlt. Weglassen, wenn sich am Bargeld nichts ändert. */
    danach?: number | null;
    /** Warum der Knopf gesperrt ist; `null` = es kann gespeichert werden. */
    grund: string | null;
    /** Zusatz über der Fußzeile, z. B. fehlendes Bargeld mit Lösung. */
    hinweis?: ReactNode;
    knopf?: string;
    speichert: boolean;
    ungespeichert: boolean;
    onSpeichern: () => void;
    onClose: () => void;
    children: ReactNode;
}

/**
 * Rahmen aller Kassen-Fenster, damit jeder Vorgang gleich läuft: Angaben, live „Danach in der Kasse“,
 * speichern. Enter speichert, ein gesperrter Knopf nennt den Grund, vor dem Wegwerfen wird gefragt.
 */
export function BuchungsDialog({ titel, untertitel, info, danach, grund, hinweis, knopf = 'Speichern', speichert, ungespeichert, onSpeichern, onClose, children }: Props) {
    const frage = useVerwerfenFrage();
    const id = useId();

    const schliesse = async () => {
        if (speichert) return;
        if (!ungespeichert || await frage()) onClose();
    };
    const absenden = (e: FormEvent) => {
        e.preventDefault();
        // Fenster im Fenster: Das Absenden des inneren darf das äußere nicht mitspeichern.
        e.stopPropagation();
        if (!grund && !speichert) onSpeichern();
    };

    return (
        <Dialog open onOpenChange={(offen) => { if (!offen) void schliesse(); }} aria-labelledby={`${id}-titel`} className={cn('w-full max-w-lg p-0', HANDY_VOLLBILD)}>
            {ungespeichert && <WechselSperre frage={frage} />}
            <form noValidate onSubmit={absenden} className="flex min-h-0 flex-1 flex-col">
                <header className="shrink-0 border-b border-slate-200 px-6 py-4 pr-14">
                    <div className="flex items-center gap-1.5">
                        <DialogTitle id={`${id}-titel`} className="leading-snug text-slate-900">{titel}</DialogTitle>
                        {info}
                    </div>
                    {untertitel && <p className="mt-1 text-sm text-slate-600">{untertitel}</p>}
                </header>
                <div className="min-h-0 flex-1 space-y-5 overflow-y-auto px-6 py-5">{children}</div>
                <footer className="shrink-0 space-y-3 border-t border-slate-200 bg-slate-50 px-6 py-4 sm:rounded-b-2xl">
                    {hinweis}
                    <div role="status" className="space-y-1 text-sm">
                        {danach !== undefined && (
                            <p className="flex items-center justify-between gap-3 text-slate-700">
                                <span className="inline-flex items-center gap-1.5"><ArrowRight className="h-4 w-4 text-slate-500" aria-hidden="true" />Danach in der Kasse:</span>
                                <strong className="text-base tabular-nums text-slate-900" data-testid="danach">{danach === null ? '–' : formatEur(danach)}</strong>
                            </p>
                        )}
                        {grund && <p id={`${id}-grund`} className="text-slate-600">{grund}</p>}
                    </div>
                    <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
                        <Button type="button" variant="outline" onClick={() => void schliesse()} disabled={speichert} className="max-sm:min-h-11">Abbrechen</Button>
                        <Button type="submit" disabled={Boolean(grund) || speichert} aria-describedby={grund ? `${id}-grund` : undefined} className="max-sm:min-h-11">
                            {speichert && <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />}{knopf}
                        </Button>
                    </div>
                </footer>
            </form>
        </Dialog>
    );
}
