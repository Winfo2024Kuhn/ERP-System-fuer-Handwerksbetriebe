import { Input } from '../../../ui/input';
import type { AbAuswahl, FritzboxEntwurf } from './fritzboxEntwurf';

const HAKEN = 'h-4 w-4 shrink-0 accent-rose-600 focus:ring-2 focus:ring-rose-500';

interface FritzboxAuswahlProps {
    entwurf: FritzboxEntwurf;
    onChange: (teil: Partial<FritzboxEntwurf>) => void;
}

/** Welche Nummern und Anrufbeantworter der FRITZ!Box ins Programm kommen. Leer, bis die Box welche gemeldet hat. Zwei Spalten im Raster der Karte. */
export function FritzboxAuswahl({ entwurf: { nummern, anrufbeantworter }, onChange }: FritzboxAuswahlProps) {
    const aendereAb = (index: number, teil: Partial<AbAuswahl>) =>
        onChange({ anrufbeantworter: anrufbeantworter.map((ab) => (ab.index === index ? { ...ab, ...teil } : ab)) });
    if (nummern.length === 0 && anrufbeantworter.length === 0) return null;
    return (
        <>
            {nummern.length > 0 && (
                <fieldset className="min-w-0">
                    <legend className="text-sm font-semibold text-slate-900">Geschäftsnummern</legend>
                    <p className="mb-2 text-xs text-slate-500">Nur Anrufe auf diese Nummern kommen in die Anrufliste. Private Nummern einfach weglassen.</p>
                    <ul className="divide-y divide-slate-100 rounded-lg border border-slate-200">
                        {nummern.map(({ nummer, gewaehlt }) => (
                            <li key={nummer}>
                                <label className="flex min-h-[2.75rem] cursor-pointer items-center gap-3 px-3 py-2 hover:bg-slate-50">
                                    <input type="checkbox" checked={gewaehlt} className={HAKEN}
                                        onChange={(e) => onChange({ nummern: nummern.map((n) => (n.nummer === nummer ? { nummer, gewaehlt: e.target.checked } : n)) })} />
                                    <span className="text-sm font-medium tabular-nums text-slate-900">{nummer}</span>
                                </label>
                            </li>
                        ))}
                    </ul>
                </fieldset>
            )}
            {anrufbeantworter.length > 0 && (
                <fieldset className="min-w-0">
                    <legend className="text-sm font-semibold text-slate-900">Anrufbeantworter</legend>
                    <p className="mb-2 text-xs text-slate-500">Angehakte Anrufbeantworter werden abgerufen. Den Namen sehen alle in der Liste, z. B. „AB Tag“.</p>
                    <ul className="divide-y divide-slate-100 rounded-lg border border-slate-200">
                        {anrufbeantworter.map((ab) => (
                            <li key={ab.index} className="flex min-h-[2.75rem] items-center gap-3 px-3 py-1">
                                <input type="checkbox" checked={ab.gewaehlt} className={HAKEN} aria-label={`Anrufbeantworter ${ab.index + 1} übernehmen`}
                                    onChange={(e) => aendereAb(ab.index, { gewaehlt: e.target.checked })} />
                                <span className="w-6 shrink-0 text-sm tabular-nums text-slate-500" title={`Anrufbeantworter ${ab.index + 1}`}>{ab.index + 1}.</span>
                                <Input value={ab.name} disabled={!ab.gewaehlt} aria-label={`Name für Anrufbeantworter ${ab.index + 1}`}
                                    onChange={(e) => aendereAb(ab.index, { name: e.target.value })}
                                    className="min-w-0 flex-1 disabled:bg-slate-50 disabled:text-slate-400" />
                            </li>
                        ))}
                    </ul>
                </fieldset>
            )}
        </>
    );
}
