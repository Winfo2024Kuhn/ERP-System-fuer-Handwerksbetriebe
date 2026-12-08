import type { ReactNode } from 'react';
import { useLocation } from 'react-router-dom';
import { EyeOff } from 'lucide-react';
import { Card } from '../ui/card';

interface BereichSchutzProps {
    /** Gehört die aktuelle Seite zum geschützten Menü-Bereich? */
    gehoertDazu: (pfad: string) => boolean;
    /** Recht des Benutzers: `null` = wird noch geprüft. */
    darf: boolean | null;
    titel: string;
    text: string;
    children: ReactNode;
}

/**
 * Schützt alle Seiten eines Menü-Bereichs, auch beim direkten Aufruf per Adresse.
 * Solange das Recht geprüft wird, bleibt es neutral (kein Aufblitzen der Seite);
 * ohne Recht erscheint ein freundlicher Hinweis statt eines Fehlers.
 * Seiten außerhalb des Bereichs laufen unverändert durch.
 */
export function BereichSchutz({ gehoertDazu, darf, titel, text, children }: BereichSchutzProps) {
    const { pathname } = useLocation();

    if (!gehoertDazu(pathname) || darf === true) return <>{children}</>;

    if (darf === null) {
        return (
            <p role="status" className="rounded-lg bg-slate-100 p-6 text-slate-600 motion-safe:animate-pulse">
                Zugang wird geprüft …
            </p>
        );
    }

    return (
        <Card className="mx-auto mt-8 flex max-w-xl flex-col items-center gap-3 p-10 text-center">
            <div className="flex h-12 w-12 items-center justify-center rounded-full bg-slate-100 text-slate-500">
                <EyeOff aria-hidden="true" className="h-6 w-6" />
            </div>
            <h2 className="text-lg font-semibold text-slate-900">{titel}</h2>
            <p className="text-slate-500">{text}</p>
        </Card>
    );
}
