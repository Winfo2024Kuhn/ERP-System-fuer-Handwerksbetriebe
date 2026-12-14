import type { ReactNode } from 'react';
import type { LucideIcon } from 'lucide-react';
import { farbFlaeche } from './kalenderArten';

/** Eine Angabe im Seitenpanel: Symbol, kleine Beschriftung, Wert darunter. */
export function DetailZeile({ Icon, beschriftung, children }: { Icon: LucideIcon; beschriftung: string; children: ReactNode }) {
    return (
        <div className="flex gap-3 py-3 first:pt-0">
            <Icon aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
            <div className="min-w-0 flex-1">
                <p className="text-xs font-medium text-slate-500">{beschriftung}</p>
                <div className="mt-0.5 break-words text-sm text-slate-900">{children}</div>
            </div>
        </div>
    );
}

/** Rundes Kennzeichen der Art (Icon in Artfarbe auf heller Fläche) für den Kopf des Panels. */
export function ArtSymbol({ Icon, farbe }: { Icon: LucideIcon; farbe: string }) {
    return (
        <span
            aria-hidden="true"
            className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg"
            style={{ backgroundColor: farbFlaeche(farbe), color: farbe }}
        >
            <Icon className="h-5 w-5" />
        </span>
    );
}
