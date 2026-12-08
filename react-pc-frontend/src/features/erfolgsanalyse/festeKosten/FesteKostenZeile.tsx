import { useMemo } from 'react';
import { Check, Loader2, Trash2 } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { Input } from '../../../components/ui/input';
import { Select } from '../../../components/ui/select-custom';
import { monatsOptionen, RHYTHMUS_OPTIONEN } from './festeKostenRegeln';
import type { FesteKostenEntwurf, Rhythmus } from './festeKostenTypen';
import type { FesteKostenZeile as Zeile } from './useFesteKostenZeilen';

/** Spalten der Zeilen und der Kopfzeile darüber (gleiches Raster). */
export const ZEILEN_RASTER = 'grid grid-cols-2 gap-2 lg:grid-cols-[minmax(0,1fr)_8.5rem_9.5rem_9.5rem_9.5rem_7.5rem]';

const LAEUFT_WEITER = 'laeuft-weiter';

interface Props {
    zeile: Zeile;
    onAendern: (entwurf: FesteKostenEntwurf) => void;
    onSpeichern: (entwurf: FesteKostenEntwurf) => void;
    onLoeschen: (entwurf: FesteKostenEntwurf) => void;
}

/** Eine Zeile „Wofür · Betrag · Wie oft · ab · bis“ mit Speichern und Löschen. */
export function FesteKostenZeile({ zeile, onAendern, onSpeichern, onLoeschen }: Props) {
    const { entwurf, geaendert, speichert } = zeile;
    const name = entwurf.bezeichnung.trim() || 'Neue Kosten';
    const setze = (teil: Partial<FesteKostenEntwurf>) => onAendern({ ...entwurf, ...teil });
    const abOptionen = useMemo(() => monatsOptionen(new Date(), [entwurf.abMonat]), [entwurf.abMonat]);
    const bisOptionen = useMemo(
        () => [{ value: LAEUFT_WEITER, label: 'läuft weiter' }, ...monatsOptionen(new Date(), [entwurf.bisMonat])],
        [entwurf.bisMonat],
    );

    return (
        <div role="group" aria-label={name} aria-busy={speichert || undefined} className={`${ZEILEN_RASTER} items-start border-b border-slate-100 py-2 last:border-b-0`}>
            <Input
                aria-label="Wofür" value={entwurf.bezeichnung} maxLength={120} placeholder="z. B. Miete Werkstatt"
                onChange={(e) => setze({ bezeichnung: e.target.value })} className="col-span-2 lg:col-span-1"
            />
            <div className="relative">
                <DecimalInput aria-label="Betrag" value={entwurf.betrag} onChange={(betrag) => setze({ betrag })} placeholder="0,00" className="pr-7 text-right tabular-nums" />
                <span className="pointer-events-none absolute right-2.5 top-2 text-sm text-slate-500" aria-hidden>€</span>
            </div>
            <Select aria-label="Wie oft" value={entwurf.rhythmus} options={RHYTHMUS_OPTIONEN} onChange={(w) => setze({ rhythmus: w as Rhythmus })} />
            <Select aria-label="Ab Monat" value={entwurf.abMonat} options={abOptionen} onChange={(abMonat) => setze({ abMonat })} />
            <Select
                aria-label="Bis Monat" value={entwurf.bisMonat ?? LAEUFT_WEITER} options={bisOptionen}
                onChange={(w) => setze({ bisMonat: w === LAEUFT_WEITER ? null : w })}
            />
            <div className="flex h-10 items-center justify-end gap-1">
                {geaendert ? (
                    <Button type="button" size="sm" onClick={() => onSpeichern(entwurf)} disabled={speichert} aria-busy={speichert || undefined}>
                        {speichert && <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden />}
                        Speichern
                    </Button>
                ) : (
                    <span className="flex items-center gap-1 px-2 text-xs text-slate-500">
                        <Check className="h-3.5 w-3.5 text-emerald-600" aria-hidden />
                        Gespeichert
                    </span>
                )}
                <Button
                    type="button" variant="ghost" size="sm" disabled={speichert}
                    aria-label={entwurf.id === null ? `${name} entfernen` : `${name} löschen`}
                    title={entwurf.id === null ? 'Zeile entfernen' : 'Löschen'}
                    onClick={() => onLoeschen(entwurf)}
                    className="px-2 text-slate-500 hover:bg-slate-100 hover:text-red-600"
                >
                    <Trash2 className="h-4 w-4" aria-hidden />
                </Button>
            </div>
        </div>
    );
}
