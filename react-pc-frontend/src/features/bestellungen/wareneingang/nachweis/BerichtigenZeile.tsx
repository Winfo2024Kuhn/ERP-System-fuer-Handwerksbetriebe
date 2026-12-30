import { useId } from 'react';
import { DecimalInput } from '../../../../components/ui/decimal-input';
import { Input } from '../../../../components/ui/input';
import { Select } from '../../../../components/ui/select-custom';
import type { EingabeFehler, Feld, PositionsEingabe } from '../berichtigung';
import { MANGEL_TEXT, mengeText } from '../stand';
import type { Mangel, NachweisPosition } from '../wareneingangTypen';

const MAENGEL = [{ value: '', label: 'Kein Mangel' }, ...Object.entries(MANGEL_TEXT).map(([value, label]) => ({ value, label }))];

interface Props {
    position: NachweisPosition;
    eingabe: PositionsEingabe;
    fehler: EingabeFehler;
    gesperrt: boolean;
    onFeld: <F extends Feld>(feld: F, wert: PositionsEingabe[F]) => void;
}

/** Eine Position beim Berichtigen: Menge, Mangel und Bemerkung in einer Zeile. */
export function BerichtigenZeile({ position: p, eingabe, fehler, gesperrt, onFeld }: Props) {
    const fehlerId = useId();
    return (
        <tr className="border-t border-slate-100 align-top">
            <th scope="row" className="px-4 py-3 text-left font-normal [overflow-wrap:anywhere]">
                <span className="font-medium text-slate-900">{p.bezeichnung}</span>
                <span className="mt-0.5 block text-[13px] text-slate-500">Laut Lieferschein {mengeText(p.lautLieferschein, p.einheit)}</span>
            </th>
            <td className="px-2 py-3">
                <div className="flex items-start gap-2">
                    <div className="min-w-0 flex-1">
                        <DecimalInput aria-label={`Angekommen: ${p.bezeichnung}`} value={eingabe.angekommen} error={fehler.angekommen} disabled={gesperrt} nullBehalten
                            onChange={text => onFeld('angekommen', text)} className="text-right tabular-nums" />
                    </div>
                    <span className="w-10 shrink-0 truncate pt-2 text-slate-600" title={p.einheit ?? undefined} data-kuerzung-erlaubt="">{p.einheit}</span>
                </div>
            </td>
            <td className="px-2 py-3">
                <Select aria-label={`Mangel: ${p.bezeichnung}`} options={MAENGEL} value={eingabe.mangel ?? ''} disabled={gesperrt}
                    onChange={wert => onFeld('mangel', (wert || null) as Mangel | null)} />
            </td>
            <td className="py-3 pl-2 pr-4">
                <Input aria-label={`Bemerkung: ${p.bezeichnung}`} value={eingabe.bemerkung} disabled={gesperrt} aria-invalid={!!fehler.bemerkung} aria-describedby={fehler.bemerkung ? fehlerId : undefined}
                    onChange={e => onFeld('bemerkung', e.target.value)} />
                {fehler.bemerkung && <p id={fehlerId} className="mt-1 text-xs text-red-700">{fehler.bemerkung}</p>}
            </td>
        </tr>
    );
}
