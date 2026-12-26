import type { ReactNode } from 'react';
import { ChevronRight } from 'lucide-react';

interface OeffnenZeileProps {
    titel: string;
    /** Was der Klick tut, nur für Screenreader: „Signatur öffnen“. */
    zweck: string;
    unterzeile?: ReactNode;
    onOeffnen: () => void;
    /** Chips und Links rechts. Ein Link braucht `relative z-10`, um über der Klickfläche zu liegen. */
    children?: ReactNode;
}

/** Listenzeile (`<li>`), die als Ganzes etwas öffnet: Der Name ist der Knopf und deckt per `::after` die ganze Zeile ab. */
export function OeffnenZeile({ titel, zweck, unterzeile, onOeffnen, children }: OeffnenZeileProps) {
    return (
        <li className="relative flex flex-wrap items-center gap-x-4 gap-y-1 px-4 py-3 transition-colors hover:bg-slate-50">
            <div className="min-w-0 flex-1 basis-48">
                <button type="button" onClick={onOeffnen} className="text-left text-sm font-medium text-slate-900 [overflow-wrap:anywhere] after:absolute after:inset-0 focus:outline-none focus-visible:after:rounded-lg focus-visible:after:ring-2 focus-visible:after:ring-rose-500">
                    {titel}<span className="sr-only">: {zweck}</span>
                </button>
                {unterzeile && <p className="text-sm text-slate-600 [overflow-wrap:anywhere]">{unterzeile}</p>}
            </div>
            <div className="flex flex-wrap items-center gap-2">{children}</div>
            <ChevronRight aria-hidden="true" className="h-4 w-4 shrink-0 text-slate-400" />
        </li>
    );
}

/** Platzhalter, solange die erste Seite einer Liste lädt. */
export function ListenGeruest({ text }: { text: string }) {
    return (
        <div role="status" aria-label={text} className="space-y-3">
            {[0, 1, 2, 3].map((i) => <div key={i} className="h-14 rounded-lg bg-slate-100 motion-safe:animate-pulse" />)}
        </div>
    );
}
