import { Pencil, Trash2 } from 'lucide-react';
import { Select } from '../../components/ui/select-custom';
import { formatEur } from '../../lib/dezimalZahl';
import { KOSTENGRUPPEN, zeilenQuelleText } from './bwaFormat';
import { VonHandGeaendertInfo } from './bwaInfos';
import type { BwaKostengruppe, BwaPosition } from './bwaTypen';

interface BwaZeilenTabelleProps {
    positionen: BwaPosition[];
    speichert: boolean;
    onGruppe: (position: BwaPosition, gruppe: BwaKostengruppe) => void;
    onAendern: (position: BwaPosition) => void;
    onLoeschen: (position: BwaPosition) => void;
}

const betrag = (wert: number | null) => (wert === null ? '–' : formatEur(wert));
const zeilenName = (p: BwaPosition) => [p.kontonummer, p.bezeichnung].filter(Boolean).join(' ');

/** Kostenzeilen einer BWA; die Kostengruppe lässt sich direkt in der Zeile ändern. */
export function BwaZeilenTabelle({ positionen, speichert, onGruppe, onAendern, onLoeschen }: BwaZeilenTabelleProps) {
    return (
        <div className="-m-1 overflow-x-auto p-1">
            <table className="w-full text-sm">
                <thead>
                    <tr className="border-b border-slate-200 text-left text-xs uppercase tracking-wide text-slate-500">
                        <th scope="col" className="py-2 pr-3 font-medium">Konto</th>
                        <th scope="col" className="py-2 pr-3 font-medium">Bezeichnung</th>
                        <th scope="col" className="py-2 pr-3 font-medium">Kostengruppe</th>
                        <th scope="col" className="py-2 pl-3 text-right font-medium">Betrag Monat</th>
                        <th scope="col" className="py-2 pl-3 text-right font-medium">Betrag bis Monat</th>
                        <th scope="col" className="py-2 pl-3 font-medium">
                            <span className="inline-flex items-center gap-1">Woher <VonHandGeaendertInfo /></span>
                        </th>
                        <th scope="col" className="py-2 pl-3"><span className="sr-only">Aktionen</span></th>
                    </tr>
                </thead>
                <tbody>
                    {positionen.map(p => (
                        <tr key={p.id} aria-label={zeilenName(p)} className="border-b border-slate-100 align-middle">
                            <td className="py-2 pr-3 tabular-nums text-slate-700">{p.kontonummer || '–'}</td>
                            <td className="py-2 pr-3 text-slate-900">{p.bezeichnung}</td>
                            <td className="w-64 py-2 pr-3">
                                <Select aria-label={`Kostengruppe für ${zeilenName(p)}`} options={KOSTENGRUPPEN} value={p.kostengruppe}
                                    disabled={speichert} onChange={wert => onGruppe(p, wert as BwaKostengruppe)} />
                            </td>
                            <td className="py-2 pl-3 text-right tabular-nums">{betrag(p.betragMonat)}</td>
                            <td className="py-2 pl-3 text-right tabular-nums">{betrag(p.betragKumuliert)}</td>
                            <td className="py-2 pl-3">
                                <span className="whitespace-nowrap rounded-full border border-slate-200 bg-white px-2 py-0.5 text-xs text-slate-700">
                                    {zeilenQuelleText(p.quelle)}
                                </span>
                                {p.manuellGeaendert && (
                                    <span className="ml-1 whitespace-nowrap rounded-full border border-amber-200 bg-amber-50 px-2 py-0.5 text-xs text-amber-800">
                                        von Hand geändert
                                    </span>
                                )}
                            </td>
                            <td className="py-2 pl-3">
                                <div className="flex justify-end gap-1">
                                    <IconKnopf label={`Zeile ${zeilenName(p)} bearbeiten`} onClick={() => onAendern(p)} disabled={speichert}>
                                        <Pencil aria-hidden="true" className="h-4 w-4" />
                                    </IconKnopf>
                                    <IconKnopf label={`Zeile ${zeilenName(p)} löschen`} onClick={() => onLoeschen(p)} disabled={speichert} gefahr>
                                        <Trash2 aria-hidden="true" className="h-4 w-4" />
                                    </IconKnopf>
                                </div>
                            </td>
                        </tr>
                    ))}
                </tbody>
            </table>
        </div>
    );
}

function IconKnopf({ label, onClick, disabled, gefahr, children }: {
    label: string; onClick: () => void; disabled: boolean; gefahr?: boolean; children: React.ReactNode;
}) {
    return (
        <button type="button" aria-label={label} title={label} onClick={onClick} disabled={disabled}
            className={`rounded p-1.5 text-slate-500 transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:opacity-50 ${gefahr ? 'hover:bg-red-50 hover:text-red-600' : 'hover:bg-rose-50 hover:text-rose-700'}`}>
            {children}
        </button>
    );
}
