import { Briefcase, Building2, Trash2 } from 'lucide-react';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { Input } from '../../../components/ui/input';
import { formatEur } from '../../../lib/dezimalZahl';
import { formatDecimalInput } from '../../../lib/numberInput';
import type { VerteilModus } from '../../../components/zuordnung/zuordnungAnteile';
import type { ZuordnungsEintrag } from './useDokumentZuordnung';

interface Props {
    eintrag: ZuordnungsEintrag;
    /** Wert ist berechnet (einziger Eintrag oder Rest im letzten) und nicht eingebbar. */
    berechnet: boolean;
    modus: VerteilModus;
    gesperrt: boolean;
    onWert: (eingabe: string) => void;
    onNotiz: (text: string) => void;
    onStreckung: (jahre: number) => void;
    onEntfernen: () => void;
}

/** Ein Projekt bzw. eine Kostenstelle im Abschnitt „Zuordnung“. */
export function ZuordnungEintragZeile({ eintrag, berechnet, modus, gesperrt, onWert, onNotiz, onStreckung, onEntfernen }: Props) {
    const name = eintrag.projektName || eintrag.kostenstelleName || '–';
    const istKostenstelle = eintrag.kostenstelleId != null;
    const Symbol = istKostenstelle ? Building2 : Briefcase;
    const prozent = formatDecimalInput(eintrag.prozentanteil ?? 0);
    const jahre = eintrag.streckungJahre && eintrag.streckungJahre > 1 ? eintrag.streckungJahre : 1;
    return (
        <li className="rounded-lg border border-slate-200 bg-white p-3 space-y-2">
            <div className="flex items-center gap-2">
                <Symbol className="h-4 w-4 shrink-0 text-slate-500" aria-hidden="true" />
                <span className="min-w-0 flex-1 truncate text-sm font-medium text-slate-900" title={name}>{name}</span>
                {istKostenstelle && <span className="shrink-0 rounded bg-slate-100 px-1.5 py-0.5 text-xs text-slate-600">Kostenstelle</span>}
                <button
                    type="button"
                    onClick={onEntfernen}
                    disabled={gesperrt}
                    aria-label={`${name} entfernen`}
                    title="Entfernen"
                    className="shrink-0 rounded p-1 text-slate-400 transition-colors hover:bg-red-50 hover:text-red-600 disabled:cursor-not-allowed disabled:opacity-50"
                >
                    <Trash2 className="h-4 w-4" aria-hidden="true" />
                </button>
            </div>
            {berechnet ? (
                <p className="text-sm tabular-nums text-slate-700">{prozent} % · {formatEur(eintrag.betrag)}</p>
            ) : (
                <div className="flex items-center gap-2 text-sm text-slate-700">
                    <div className="w-24">
                        <DecimalInput
                            value={eintrag.eingabe}
                            onChange={onWert}
                            aria-label={modus === 'prozent' ? `Anteil ${name} in Prozent` : `Betrag ${name} in Euro`}
                            disabled={gesperrt}
                            className="h-8 text-right tabular-nums"
                        />
                    </div>
                    <span>{modus === 'prozent' ? '%' : '€'}</span>
                    <span className="tabular-nums text-slate-500">= {modus === 'prozent' ? formatEur(eintrag.betrag) : `${prozent} %`}</span>
                </div>
            )}
            <div className="flex flex-wrap items-center gap-2">
                <Input
                    value={eintrag.beschreibung}
                    onChange={e => onNotiz(e.target.value)}
                    placeholder="Notiz, z. B. Dachlatten"
                    aria-label={`Notiz zu ${name}`}
                    disabled={gesperrt}
                    className="h-8 min-w-0 flex-1 text-sm"
                />
                {istKostenstelle && (
                    <label className="flex shrink-0 items-center gap-1.5 text-xs text-slate-600">
                        verteilen über
                        <span className="w-12">
                            <DecimalInput
                                value={String(jahre)}
                                onChange={wert => onStreckung(Number(wert) || 1)}
                                integer
                                min={1}
                                max={20}
                                aria-label={`Kosten ${name} verteilen über Jahre`}
                                disabled={gesperrt}
                                className="h-8 text-center"
                            />
                        </span>
                        {jahre === 1 ? 'Jahr' : 'Jahre'}
                    </label>
                )}
            </div>
        </li>
    );
}
