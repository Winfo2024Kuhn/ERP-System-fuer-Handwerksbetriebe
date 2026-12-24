import { useEffect, useId, useRef, useState } from 'react';
import { Check, Copy } from 'lucide-react';
import { Button } from '../../../ui/button';
import type { MacBefehl } from './launcherApi';

const KOPIERT_ANZEIGE_MS = 2000;

const MAC_SCHRITTE = [
    'Am Mac das Programm „Terminal“ öffnen: ⌘ + Leertaste drücken, „Terminal“ tippen, Enter.',
    'Befehl einfügen (⌘ + V) und Enter drücken.',
    'Warten, bis „Fertig!“ erscheint. Dann kann das Fenster zu.',
];

type KopierStatus = 'offen' | 'kopiert' | 'manuell';

/** Der fertige Befehl zum Kopieren, mit den drei Schritten am Mac. */
export function MacBefehlAnzeige({ befehl, gueltigMinuten }: MacBefehl) {
    const feldId = useId();
    const feldRef = useRef<HTMLTextAreaElement>(null);
    const [kopierStatus, setKopierStatus] = useState<KopierStatus>('offen');

    useEffect(() => {
        if (kopierStatus !== 'kopiert') return;
        const zeitgeber = setTimeout(() => setKopierStatus('offen'), KOPIERT_ANZEIGE_MS);
        return () => clearTimeout(zeitgeber);
    }, [kopierStatus]);

    const allesMarkieren = () => feldRef.current?.select();

    const kopieren = () => {
        // Ohne https (außer localhost) gibt es keine Zwischenablage für Webseiten: dann markieren und ⌘ + C erklären.
        const vonHandKopieren = () => {
            feldRef.current?.focus();
            allesMarkieren();
            setKopierStatus('manuell');
        };
        if (!navigator.clipboard?.writeText) {
            vonHandKopieren();
            return;
        }
        navigator.clipboard.writeText(befehl).then(() => setKopierStatus('kopiert'), vonHandKopieren);
    };

    const kopiert = kopierStatus === 'kopiert';

    return (
        <div className="flex flex-col gap-3">
            <div className="flex flex-col gap-1.5">
                <label htmlFor={feldId} className="text-xs font-medium text-slate-600">
                    Befehl für das Terminal
                </label>
                <textarea
                    ref={feldRef}
                    id={feldId}
                    readOnly
                    value={befehl}
                    rows={3}
                    spellCheck={false}
                    autoCapitalize="off"
                    autoCorrect="off"
                    onFocus={allesMarkieren}
                    onClick={allesMarkieren}
                    className="w-full resize-none select-all break-all rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 font-mono text-xs leading-relaxed text-slate-800 [field-sizing:content] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                />
            </div>
            <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
                <Button variant="outline" size="sm" className="rounded-lg" onClick={kopieren}>
                    {kopiert
                        ? <Check aria-hidden="true" className="h-4 w-4" />
                        : <Copy aria-hidden="true" className="h-4 w-4" />}
                    {kopiert ? 'Kopiert' : 'Kopieren'}
                </Button>
                <p role="status" className="text-sm text-slate-700">
                    {kopierStatus === 'manuell' && 'Bitte mit ⌘ + C kopieren.'}
                    {kopiert && <span className="sr-only">Befehl kopiert.</span>}
                </p>
            </div>
            <ol className="flex flex-col gap-2 text-sm text-slate-600">
                {MAC_SCHRITTE.map((schritt, index) => (
                    <li key={schritt} className="flex items-start gap-2">
                        <span
                            aria-hidden="true"
                            className="mt-px flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-slate-100 text-xs font-semibold text-slate-700"
                        >
                            {index + 1}
                        </span>
                        <span>{schritt}</span>
                    </li>
                ))}
            </ol>
            <p className="text-xs text-slate-500">
                Der Befehl gilt {gueltigMinuten} Minuten und nur ein einziges Mal. Erstell danach einen neuen,
                auch wenn das Terminal „error: 404“ meldet.
            </p>
        </div>
    );
}
