import { useRef } from 'react';
import { ImagePlus, Loader2, X } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { cn } from '../../../lib/utils';
import { MAX_MUSTERBILDER, MUSTER_TYPEN } from './musterBild';
import { istErlaubtesBildDataUri } from './signaturSicherheit';
import type { useMusterbilder } from './useMusterbilder';

/** Größer wird kein vorbereitetes Musterbild (siehe `verkleinereMusterbild`). */
const ANZEIGE_MAX_BYTES = 5 * 1024 * 1024;

interface MusterbilderFeldProps {
    muster: ReturnType<typeof useMusterbilder>;
    /** Warum gerade keine Bilder gehen; `null` = sie gehen. */
    grund: string | null;
    /** Die KI arbeitet gerade. */
    gesperrt: boolean;
    /** Es wird gerade ein Bild über das Fenster gezogen. */
    drueber: boolean;
    onDateien: (dateien: File[]) => void;
    onEntfernen: (id: number) => void;
}

/** Bilder, die der KI als Vorbild dienen: hinzufügen, ansehen, entfernen. */
export function MusterbilderFeld({ muster, grund, gesperrt, drueber, onDateien, onEntfernen }: MusterbilderFeldProps) {
    const dateiRef = useRef<HTMLInputElement>(null);
    const voll = muster.bilder.length >= MAX_MUSTERBILDER;
    const zu = gesperrt || grund !== null || muster.laedt || voll;

    return (
        <div className={cn('space-y-2 rounded-lg border border-dashed p-3 transition-colors', drueber ? 'border-rose-400 bg-rose-50' : 'border-slate-300')}>
            <div className="flex flex-wrap items-center gap-x-3 gap-y-2">
                <input ref={dateiRef} type="file" multiple accept={MUSTER_TYPEN.join(',')} disabled={zu} className="sr-only" tabIndex={-1} aria-label="Musterbild auswählen"
                    onChange={(e) => {
                        const dateien = Array.from(e.target.files ?? []);
                        e.target.value = '';
                        if (dateien.length > 0) onDateien(dateien);
                    }} />
                <Button type="button" variant="outline" size="sm" disabled={zu} onClick={() => dateiRef.current?.click()}>
                    {muster.laedt ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" /> : <ImagePlus aria-hidden="true" className="h-4 w-4" />}
                    Bild hinzufügen
                </Button>
                <p className="min-w-0 flex-1 text-xs text-slate-600">
                    {grund ?? (drueber ? 'Bild jetzt loslassen' : voll ? `Mehr als ${MAX_MUSTERBILDER} Bilder gehen nicht. Entferne eins, um ein anderes hinzuzufügen.`
                        : `Oder hierher ziehen, Screenshot mit Strg+V einfügen. Höchstens ${MAX_MUSTERBILDER} Bilder, PNG, JPG oder WebP.`)}
                </p>
            </div>
            {muster.bilder.length > 0 && (
                <ul aria-label="Musterbilder" className="flex flex-wrap gap-2">
                    {muster.bilder.map((b) => (
                        <li key={b.id} className="w-40 overflow-hidden rounded-lg border border-slate-200 bg-white">
                            <img src={istErlaubtesBildDataUri(b.dataUri, ANZEIGE_MAX_BYTES) ? b.dataUri : undefined} alt={`Musterbild ${b.name}`} className="h-20 w-full bg-slate-50 object-contain" />
                            <div className="flex items-center gap-1 border-t border-slate-200 pl-2">
                                <span data-kuerzung-erlaubt className="min-w-0 flex-1 truncate text-xs text-slate-700" title={b.name}>{b.name}</span>
                                <button type="button" disabled={gesperrt} aria-label={`${b.name} entfernen`} title="Entfernen" onClick={() => onEntfernen(b.id)}
                                    className="rounded p-1.5 text-slate-600 transition-colors hover:bg-rose-50 hover:text-rose-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:opacity-50">
                                    <X aria-hidden="true" className="h-4 w-4" />
                                </button>
                            </div>
                        </li>
                    ))}
                </ul>
            )}
            {!grund && (
                <p className="text-xs text-slate-600">
                    {muster.bilder.length > 0 && 'Die Bilder gelten für die ganze Unterhaltung, bis du sie entfernst. '}
                    Sie gehen vollständig an den KI-Anbieter, mit allem, was darauf zu sehen ist.
                </p>
            )}
        </div>
    );
}
