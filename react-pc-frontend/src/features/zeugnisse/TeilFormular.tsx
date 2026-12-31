import { useId } from 'react';
import { Trash2 } from 'lucide-react';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { cn } from '../../lib/utils';
import { MAX_ART, MAX_BEZEICHNUNG, type TeilEntwurf } from './aufteilungEntwurf';
import { angabenText } from './zeugnisTexte';

interface Props {
    teil: TeilEntwurf;
    nr: number;
    aktiv: boolean;
    seitenFehler: string | null;
    /** Grund, warum der Teil nicht gelöscht werden kann. */
    loeschGrund: string | null;
    /** Alle Teile, um Zeilen zu verschieben. */
    teilOptionen: { value: string; label: string }[];
    onAktiv: () => void;
    onAendern: (felder: Partial<Pick<TeilEntwurf, 'seiten' | 'bezeichnung' | 'art'>>) => void;
    onLoeschen: () => void;
    onZeile: (zeileId: number, nach: string) => void;
}

/** Ein Teil der PDF: Seiten, Bezeichnung, Art und die Materialien, die auf diesen Seiten stehen. */
export function TeilFormular({ teil, nr, aktiv, seitenFehler, loeschGrund, teilOptionen, onAktiv, onAendern, onLoeschen, onZeile }: Props) {
    const id = useId();
    return (
        <fieldset onFocus={onAktiv} className={cn('min-w-0 rounded-lg border-2 p-3 transition-colors', aktiv ? 'border-rose-600' : 'border-slate-200')}>
            <legend className="sr-only">Teil {nr}</legend>
            <div className="mb-2 flex items-center justify-between gap-2">
                <button type="button" onClick={onAktiv} aria-pressed={aktiv}
                    className="rounded text-sm font-semibold text-slate-900 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                    Teil {nr}{aktiv && <span className="ml-2 font-normal text-slate-600">Klick rechts auf die Seiten</span>}
                </button>
                <span title={loeschGrund ?? 'Teil löschen'}>
                    <button type="button" onClick={onLoeschen} disabled={!!loeschGrund} aria-label={`Teil ${nr} löschen`} aria-describedby={loeschGrund ? `${id}-loeschen` : undefined}
                        className="rounded-lg p-2 text-slate-500 transition-colors hover:bg-rose-50 hover:text-rose-600 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:cursor-not-allowed disabled:opacity-40">
                        <Trash2 className="h-4 w-4" aria-hidden="true" />
                    </button>
                </span>
                {loeschGrund && <span id={`${id}-loeschen`} className="sr-only">{loeschGrund}</span>}
            </div>
            <div className="grid grid-cols-[minmax(0,1fr)_6rem] gap-2">
                <div className="col-span-2">
                    <Label htmlFor={`${id}-bezeichnung`}>Bezeichnung</Label>
                    <Input id={`${id}-bezeichnung`} aria-label={`Bezeichnung von Teil ${nr}`} value={teil.bezeichnung} maxLength={MAX_BEZEICHNUNG} required
                        placeholder="z. B. Flachstahl S235JR" onChange={e => onAendern({ bezeichnung: e.target.value })} />
                </div>
                <div>
                    <Label htmlFor={`${id}-seiten`}>Seiten</Label>
                    <Input id={`${id}-seiten`} aria-label={`Seiten von Teil ${nr}`} value={teil.seiten} placeholder="z. B. 1-2,4" required
                        aria-invalid={!!seitenFehler} aria-describedby={seitenFehler ? `${id}-seitenfehler` : undefined} onChange={e => onAendern({ seiten: e.target.value })} />
                </div>
                <div>
                    <Label htmlFor={`${id}-art`}>Art</Label>
                    <Input id={`${id}-art`} aria-label={`Art von Teil ${nr}`} value={teil.art} maxLength={MAX_ART} placeholder="z. B. 3.1" onChange={e => onAendern({ art: e.target.value })} />
                </div>
            </div>
            {seitenFehler && <p id={`${id}-seitenfehler`} className="mt-1 text-sm text-red-700">{seitenFehler}</p>}
            {teil.zeilen.length > 0 && (
                <ul aria-label={`Material in Teil ${nr}`} className="mt-3 space-y-2 border-t border-slate-200 pt-3 text-sm">
                    {teil.zeilen.map(zeile => (
                        <li key={zeile.id} className="grid grid-cols-[minmax(0,1fr)_6rem] items-center gap-2">
                            <span className="min-w-0 break-words">
                                <span className="text-slate-900">{zeile.bezeichnung}</span>
                                <span className="block text-xs text-slate-500">{angabenText(zeile)}</span>
                            </span>
                            {teilOptionen.length > 1 && (
                                <Select aria-label={`Teil für „${zeile.bezeichnung}“`} options={teilOptionen} value={teil.schluessel} onChange={nach => onZeile(zeile.id, nach)} />
                            )}
                        </li>
                    ))}
                </ul>
            )}
        </fieldset>
    );
}
