import { useLayoutEffect, useRef, useState } from 'react';
import { CheckCircle2 } from 'lucide-react';
import { Input } from '../../../components/ui/input';
import { formatIban, ibanLand, IBAN_MAX_LAENGE, normalisiereIban, pruefeIban } from '../../../lib/iban';
import { cn } from '../../../lib/utils';

interface Props {
    id: string;
    wert: string;
    onAendern: (wert: string) => void;
    /** Nach einem Speicherversuch zeigt das Feld jeden Fehler sofort. */
    erzwingeMeldung?: boolean;
    autoFocus?: boolean;
}

/** Wie viele Buchstaben/Ziffern vor `position` stehen; damit bleibt der Cursor beim Umformatieren an seiner Stelle. */
const zeichenVor = (text: string, position: number) => text.slice(0, position).replace(/[^A-Za-z0-9]/g, '').length;

function positionNach(formatiert: string, zeichen: number): number {
    let gezaehlt = 0;
    for (let i = 0; i < formatiert.length; i++) {
        if (gezaehlt === zeichen) return i;
        if (formatiert[i] !== ' ') gezaehlt++;
    }
    return formatiert.length;
}

/**
 * IBAN-Eingabe: setzt beim Tippen Vierergruppen und Großbuchstaben, prüft live Länge und Prüfziffer
 * (`lib/iban.ts`). Ein Fehler erscheint, sobald die IBAN vollständig ist oder das Feld verlassen wurde.
 */
export function IbanFeld({ id, wert, onAendern, erzwingeMeldung, autoFocus }: Props) {
    const ref = useRef<HTMLInputElement>(null);
    const cursor = useRef<number | null>(null);
    const [verlassen, setVerlassen] = useState(false);

    useLayoutEffect(() => {
        if (cursor.current !== null && ref.current === document.activeElement) {
            ref.current?.setSelectionRange(cursor.current, cursor.current);
        }
        cursor.current = null;
    }, [wert]);

    const roh = normalisiereIban(wert);
    const fehler = pruefeIban(wert);
    const land = ibanLand(roh.slice(0, 2));
    const vollstaendig = roh.length >= (land?.laenge ?? IBAN_MAX_LAENGE);
    const ohneLand = roh.length > 0 && !/^[A-Z]{0,2}$/.test(roh.slice(0, 2));
    const zeigeFehler = fehler !== null && (erzwingeMeldung || (roh.length > 0 && (verlassen || vollstaendig || ohneLand)));

    let status: { text: string; ton: 'ok' | 'fehler' | 'hinweis' };
    if (zeigeFehler && fehler) status = { text: fehler, ton: 'fehler' };
    else if (!fehler) status = { text: land ? `IBAN stimmt · ${land.name.replace(/^(der|den) /, '')}` : 'IBAN stimmt', ton: 'ok' };
    else if (land && roh.length < land.laenge) status = { text: `${land.laenge} Zeichen, noch ${land.laenge - roh.length}`, ton: 'hinweis' };
    else status = { text: 'Beginnt mit dem Länderkürzel, z. B. DE', ton: 'hinweis' };

    return (
        <div className="space-y-1">
            <Input
                ref={ref}
                id={id}
                value={wert}
                autoFocus={autoFocus}
                autoComplete="off"
                spellCheck={false}
                inputMode="text"
                placeholder="DE00 0000 0000 0000 0000 00"
                aria-invalid={status.ton === 'fehler' || undefined}
                aria-describedby={`${id}-status`}
                className="h-10 font-mono tracking-wide tabular-nums"
                onChange={(e) => {
                    const formatiert = formatIban(e.target.value);
                    cursor.current = positionNach(formatiert, zeichenVor(e.target.value, e.target.selectionStart ?? e.target.value.length));
                    onAendern(formatiert);
                }}
                onBlur={() => setVerlassen(true)}
            />
            <p
                id={`${id}-status`}
                aria-live="polite"
                className={cn('flex items-center gap-1.5 text-sm', {
                    'text-red-600': status.ton === 'fehler',
                    'text-emerald-700': status.ton === 'ok',
                    'text-slate-500': status.ton === 'hinweis',
                })}
            >
                {status.ton === 'ok' && <CheckCircle2 aria-hidden className="h-4 w-4" />}
                {status.text}
            </p>
        </div>
    );
}
