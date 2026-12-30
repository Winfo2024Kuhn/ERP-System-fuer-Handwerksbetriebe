import { AlertCircle, AlertTriangle, Check, Clock, PackageCheck } from 'lucide-react';
import { StatusChip } from '../../../../components/ui/status-chip';
import { cn } from '../../../../lib/utils';
import { hinweisText, MANGEL_TEXT, mengeText } from '../stand';
import type { NachweisFoto, NachweisPosition } from '../wareneingangTypen';
import { FotoReihe } from './FotoReihe';

interface Props {
    titel: string;
    positionen: NachweisPosition[];
    fotos: NachweisFoto[];
    /** Ohne Kontrolle gibt es keine Spalte „Angekommen“ und kein „Passt“. */
    kontrolliert: boolean;
    onFoto: (foto: NachweisFoto) => void;
}

const SPALTE = 'px-3 py-2 text-right font-medium';
const MENGE = 'whitespace-nowrap px-3 py-3 text-right tabular-nums';

function Ergebnis({ position: { mangel, mangelOffen, hinweis }, kontrolliert }: { position: NachweisPosition; kontrolliert: boolean }) {
    const h = hinweisText(hinweis);
    return (
        <div className="flex flex-col items-start gap-1.5">
            {mangel && !mangelOffen && <StatusChip art="gut" symbol={PackageCheck}>{`${MANGEL_TEXT[mangel]}, geklärt`}</StatusChip>}
            {mangel && mangelOffen && <StatusChip art="schlecht" symbol={AlertCircle}>{MANGEL_TEXT[mangel]}</StatusChip>}
            {h && <StatusChip art={h.wichtig ? 'achtung' : 'neutral'} symbol={h.wichtig ? AlertTriangle : Clock}>{h.text}</StatusChip>}
            {!mangel && !h && kontrolliert && <span className="inline-flex items-center gap-1.5 text-slate-600"><Check aria-hidden="true" className="h-4 w-4 text-emerald-600" />Passt</span>}
        </div>
    );
}

/** Positionen einer Lieferung: bestellt, laut Lieferschein und angekommen nebeneinander, Bemerkung und Fotos direkt darunter. */
export function PositionenTabelle({ titel, positionen, fotos, kontrolliert, onFoto }: Props) {
    return (
        <div className="overflow-x-auto rounded-lg border border-slate-200">
            <table aria-label={titel} className="w-full table-fixed text-sm text-slate-700">
                <colgroup>
                    <col />
                    <col className="w-24" />
                    <col className="w-36" />
                    {kontrolliert && <col className="w-32" />}
                    <col className="w-56" />
                </colgroup>
                <thead className="bg-slate-50 text-slate-600">
                    <tr>
                        <th scope="col" className="px-4 py-2 text-left font-medium">Position</th>
                        <th scope="col" className={SPALTE}>Bestellt</th>
                        <th scope="col" className={SPALTE}>Laut Lieferschein</th>
                        {kontrolliert && <th scope="col" className={SPALTE}>Angekommen</th>}
                        <th scope="col" className="py-2 pl-5 pr-4 text-left font-medium">{kontrolliert ? 'Ergebnis' : 'Hinweis'}</th>
                    </tr>
                </thead>
                {positionen.map((p, index) => {
                    const eigene = p.id === null ? [] : fotos.filter(f => f.positionId === p.id);
                    const angaben = [p.artikelnummer && `Art.-Nr. ${p.artikelnummer}`, p.werkstoff, p.abmessung, p.charge && `Charge ${p.charge}`].filter(Boolean).join(' · ');
                    return (
                        <tbody key={p.id ?? `neu-${index}`} className="border-t border-slate-100">
                            <tr className="align-top">
                                <th scope="row" className="px-4 py-3 text-left font-normal [overflow-wrap:anywhere]">
                                    <span className="font-medium text-slate-900">{p.bezeichnung}</span>
                                    {angaben && <span className="mt-0.5 block text-[13px] text-slate-500">{angaben}</span>}
                                </th>
                                <td className={MENGE}>{mengeText(p.bestellt, p.bestelltEinheit)}</td>
                                <td className={MENGE}>{mengeText(p.lautLieferschein, p.einheit)}</td>
                                {kontrolliert && <td className={cn(MENGE, 'font-semibold', p.mangelOffen && p.mangel === 'MENGE_FALSCH' ? 'text-red-700' : 'text-slate-900')}>{mengeText(p.angekommen, p.einheit)}</td>}
                                <td className="py-3 pl-5 pr-4"><Ergebnis position={p} kontrolliert={kontrolliert} /></td>
                            </tr>
                            {(p.bemerkung || eigene.length > 0) && (
                                <tr>
                                    <td colSpan={kontrolliert ? 5 : 4} className="space-y-2 px-4 pb-3">
                                        {p.bemerkung && <p className="[overflow-wrap:anywhere]">{p.bemerkung}</p>}
                                        {eigene.length > 0 && <FotoReihe fotos={eigene} zu={p.bezeichnung} onOeffnen={onFoto} />}
                                    </td>
                                </tr>
                            )}
                        </tbody>
                    );
                })}
            </table>
        </div>
    );
}
