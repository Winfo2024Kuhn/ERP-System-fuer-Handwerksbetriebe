import { useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { Loader2 } from 'lucide-react';
import { useNavigationsSperre } from '../../hooks/useNavigationsSperre';
import { cn } from '../../lib/utils';
import { Button } from '../ui/button';
import { UngespeichertContext, type UngespeichertWache } from './useUngespeichert';

/**
 * Umschließt den Seiteninhalt: Karten darin melden Ungespeichertes an die
 * Wache. Solange etwas offen ist, hält er Seitenwechsel an und warnt beim
 * Schließen des Fensters. Wechsel auf derselben Seite (Reiter, Thema) fragt
 * die Seite selbst über `wache.darfVerlassen`. Wartet ein Wechsel auf das
 * laufende Speichern, steht das sichtbar unten in der Mitte.
 *
 * Liegen mehrere Bereiche auf einer Seite (z. B. je Reiter einer), kommt ein
 * gemeinsamer außen herum: Seitenwechsel fragt dann nur der äußere, einmal für
 * alles. Der Router lässt ohnehin nur eine Sperre zugleich gelten.
 */
export function UngespeichertBereich({ wache, children }: { wache: UngespeichertWache; children: ReactNode }) {
    const aussen = useContext(UngespeichertContext)?.anmelden;
    const { anmelden } = wache;
    const gemeinsam = useMemo<UngespeichertWache>(() => (aussen ? {
        ...wache,
        anmelden: (id, optionen) => {
            const abmelden = [anmelden(id, optionen), aussen(id, optionen)];
            return () => abmelden.forEach((ab) => ab());
        },
    } : wache), [wache, anmelden, aussen]);
    return (
        <UngespeichertContext.Provider value={gemeinsam}>
            {/* Erst bei Bedarf einhängen: Die Sperre braucht einen Data-Router. */}
            {wache.offen && !aussen && <SeitenSperre wache={wache} />}
            {children}
            {wache.wartet && <WarteHinweis onHierBleiben={wache.hierBleiben} />}
        </UngespeichertContext.Provider>
    );
}

function SeitenSperre({ wache }: { wache: UngespeichertWache }) {
    useNavigationsSperre({
        sperren: ({ currentLocation, nextLocation }) => currentLocation.pathname !== nextLocation.pathname,
        entscheiden: async (signal) => wache.darfVerlassen('seite', signal),
        beimSchliessenWarnen: true,
    });
    return null;
}

/** Meist ist das Speichern sofort fertig: Erst nach einem Moment zeigen, damit nichts aufblitzt. */
const HINWEIS_NACH_MS = 300;

function WarteHinweis({ onHierBleiben }: { onHierBleiben: () => void }) {
    const [sichtbar, setSichtbar] = useState(false);
    useEffect(() => {
        const uhr = window.setTimeout(() => setSichtbar(true), HINWEIS_NACH_MS);
        return () => window.clearTimeout(uhr);
    }, []);
    return (
        <div className="pointer-events-none fixed inset-x-4 bottom-20 z-40 flex justify-center">
            <div className={cn(sichtbar && 'pointer-events-auto flex flex-wrap items-center gap-3 rounded-lg border border-slate-200 bg-white px-4 py-2.5 text-sm text-slate-900 shadow-lg')}>
                {/* Die Ansage steht schon leer da, damit Screenreader den Text beim Einblenden vorlesen. */}
                <p role="status" aria-live="polite" className="flex items-center gap-3">
                    {sichtbar && (
                        <>
                            <Loader2 aria-hidden="true" className="h-4 w-4 shrink-0 text-rose-600 motion-safe:animate-spin" />
                            Wird noch gespeichert. Danach geht es weiter.
                        </>
                    )}
                </p>
                {sichtbar && <Button variant="outline" size="sm" onClick={onHierBleiben}>Hier bleiben</Button>}
            </div>
        </div>
    );
}
