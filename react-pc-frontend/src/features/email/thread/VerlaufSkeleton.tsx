import { cn } from '../../../lib/utils';

const TEXTZEILEN = ['w-2/5', 'w-11/12', 'w-10/12', 'w-full', 'w-7/12'];
const SCHLUSSZEILEN = ['w-10/12', 'w-9/12', 'w-1/3'];

/** Balken in der Mitte einer Textzeile: Die Zeile ist so hoch wie der echte Text, der Balken schmaler. */
function Balken({ zeile, breite }: { zeile: string; breite: string }) {
    return <div className={cn('flex items-center', zeile)}><div className={cn('h-2.5 rounded bg-slate-200', breite)} /></div>;
}

/**
 * Platzhalter, solange ein E-Mail-Verlauf lädt (E-Mail-Center und E-Mail-Reiter). Er sieht aus wie eine
 * aufgeklappte Nachricht: Abstände und Zeilenhöhen folgen `EmailThreadView` und `EmailThreadBubble`,
 * damit beim Eintreffen nichts springt. Ändert sich dort der Kopf, hier mitziehen.
 */
export function VerlaufSkeleton() {
    return (
        <div className="relative flex min-h-0 flex-1 flex-col">
            {/* Neben dem aria-busy-Bereich: Was darin steht, halten Vorleseprogramme zurück. */}
            <p role="status" className="sr-only">E-Mail wird geladen</p>
            <div data-testid="verlauf-laedt" aria-busy="true" className="flex-1 min-h-0 overflow-hidden bg-slate-50 px-3 py-3">
                <div aria-hidden="true" className="motion-safe:animate-pulse">
                    {/* Tagestrenner */}
                    <div className="flex items-center gap-2 my-3">
                        <div className="flex-1 h-px bg-slate-200" />
                        <div className="flex h-[26px] w-28 items-center justify-center rounded-full border border-slate-200 bg-white shadow-sm">
                            <div className="h-2 w-16 rounded bg-slate-200" />
                        </div>
                        <div className="flex-1 h-px bg-slate-200" />
                    </div>

                    <div data-testid="verlauf-laedt-karte" className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden mb-2">
                        {/* Kopf: Absender mit Uhrzeit, Von, An */}
                        <div className="flex items-start gap-2 px-3 py-3">
                            <div className="w-9 h-9 shrink-0 mt-0.5 rounded-full bg-slate-200" />
                            <div className="flex-1 min-w-0">
                                <div className="flex items-center justify-between mb-0.5">
                                    <div className="h-5 w-40 flex items-center"><div className="h-3 w-full rounded bg-slate-300" /></div>
                                    <div className="mr-6 h-2.5 w-9 rounded bg-slate-200" />
                                </div>
                                <Balken zeile="h-4" breite="w-64 max-w-full" />
                                <Balken zeile="mt-0.5 h-4" breite="w-52 max-w-full" />
                            </div>
                        </div>
                        <div className="h-px bg-slate-100 mx-5" />

                        {/* Text, Bild, Text */}
                        <div className="px-4 py-3">
                            {TEXTZEILEN.map(breite => <Balken key={breite} zeile="h-[21px]" breite={breite} />)}
                            <div className="my-3 h-44 w-full max-w-xl rounded-lg bg-slate-100" />
                            {SCHLUSSZEILEN.map(breite => <Balken key={breite} zeile="h-[21px]" breite={breite} />)}
                        </div>
                    </div>
                </div>
            </div>
        </div>
    );
}
