import { AlertCircle, Banknote, BarChart3, CreditCard, Loader2, RefreshCw, Wallet } from 'lucide-react';
import { KpiTile } from '../../components/kasse/KassenbuchJournal';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { DatePicker } from '../../components/ui/datepicker';
import { formatBetrag } from '../../lib/dezimalZahl';
import type { Auswertung, AuswertungZeile, SachkontoTyp } from '../../types';
import { Feld } from './Feld';

const typLabel: Record<SachkontoTyp, string> = {
    AUFWAND: 'Aufwand', ERTRAG: 'Ertrag', PRIVAT: 'Privat', NEUTRAL: 'Neutral',
};
const typFarbe: Record<SachkontoTyp, string> = {
    AUFWAND: 'bg-amber-100 text-amber-700',
    ERTRAG: 'bg-emerald-100 text-emerald-700',
    PRIVAT: 'bg-fuchsia-100 text-fuchsia-700',
    NEUTRAL: 'bg-slate-100 text-slate-600',
};

/** Reiter „Auswertung“: Summen nach Sachkonto für einen Zeitraum. Daten kommen aus `useAuswertung`. */
export function AuswertungAnsicht({ auswertung, loading, von, bis, onVonChange, onBisChange, onReload }: {
    auswertung: Auswertung | null;
    loading: boolean;
    von: string;
    bis: string;
    onVonChange: (v: string) => void;
    onBisChange: (v: string) => void;
    onReload: () => void;
}) {
    const ergebnis = auswertung
        ? (auswertung.summeErtrag - auswertung.summeAufwand)
        : 0;

    return (
        <div className="space-y-4">
            <Card className="p-4 flex flex-wrap items-end gap-3">
                <Feld label="Von">
                    <DatePicker aria-label="Von" value={von} onChange={onVonChange} />
                </Feld>
                <Feld label="Bis">
                    <DatePicker aria-label="Bis" value={bis} onChange={onBisChange} />
                </Feld>
                <Button variant="outline" onClick={onReload} disabled={loading}>
                    {loading ? <Loader2 className="w-4 h-4 mr-2 motion-safe:animate-spin" aria-hidden="true" /> : <RefreshCw className="w-4 h-4 mr-2" aria-hidden="true" />}
                    Aktualisieren
                </Button>
            </Card>

            {loading ? (
                <div className="flex justify-center py-16"><Loader2 className="w-8 h-8 motion-safe:animate-spin text-rose-500" aria-hidden="true" /></div>
            ) : !auswertung ? (
                <Card className="p-12 text-center text-slate-500"><BarChart3 className="w-12 h-12 mx-auto mb-3 opacity-30" aria-hidden="true" /><p>Noch keine Auswertung geladen.</p></Card>
            ) : (
                <>
                    <div className="grid grid-cols-2 md:grid-cols-4 gap-3">
                        <KpiTile label="Erträge" value={`${formatBetrag(auswertung.summeErtrag)} €`} icon={<Banknote className="w-5 h-5 text-emerald-600" aria-hidden="true" />} />
                        <KpiTile label="Aufwand" value={`${formatBetrag(auswertung.summeAufwand)} €`} icon={<CreditCard className="w-5 h-5 text-amber-600" aria-hidden="true" />} />
                        <KpiTile label="Privatentnahmen" value={`${formatBetrag(auswertung.summePrivat)} €`} icon={<Wallet className="w-5 h-5 text-fuchsia-600" aria-hidden="true" />} />
                        <KpiTile label="Ergebnis" value={`${formatBetrag(ergebnis)} €`} icon={<BarChart3 className={`w-5 h-5 ${ergebnis < 0 ? 'text-red-500' : 'text-emerald-600'}`} aria-hidden="true" />} highlight />
                    </div>

                    {auswertung.summeOhneKonto > 0 && (
                        <div className="bg-amber-50 border border-amber-200 rounded-lg p-3 text-sm text-amber-800 inline-flex items-center gap-2">
                            <AlertCircle className="w-4 h-4" aria-hidden="true" />
                            {formatBetrag(auswertung.summeOhneKonto)} € sind noch keinem Sachkonto zugeordnet.
                        </div>
                    )}

                    <Card className="overflow-hidden">
                        <table className="w-full text-sm">
                            <thead className="bg-slate-50 text-slate-600">
                                <tr>
                                    <th className="text-left px-4 py-2 font-medium">Nr.</th>
                                    <th className="text-left px-4 py-2 font-medium">Konto</th>
                                    <th className="text-left px-4 py-2 font-medium">Typ</th>
                                    <th className="text-right px-4 py-2 font-medium">Belege</th>
                                    <th className="text-right px-4 py-2 font-medium">Summe brutto</th>
                                </tr>
                            </thead>
                            <tbody className="divide-y divide-slate-100">
                                {auswertung.zeilen.length === 0 ? (
                                    <tr><td colSpan={5} className="text-center py-8 text-slate-400">Keine validierten Belege im Zeitraum.</td></tr>
                                ) : auswertung.zeilen.map((z: AuswertungZeile, i) => (
                                    <tr key={z.sachkontoId ?? `none-${i}`} className="hover:bg-slate-50">
                                        <td className="px-4 py-2 text-slate-500 tabular-nums">{z.nummer ?? '–'}</td>
                                        <td className="px-4 py-2 font-medium text-slate-900">{z.bezeichnung}</td>
                                        <td className="px-4 py-2">
                                            {z.kontoTyp ? (
                                                <span className={`text-xs px-2 py-0.5 rounded-full ${typFarbe[z.kontoTyp]}`}>
                                                    {typLabel[z.kontoTyp]}
                                                </span>
                                            ) : (
                                                <span className="text-xs px-2 py-0.5 rounded-full bg-red-100 text-red-700">offen</span>
                                            )}
                                        </td>
                                        <td className="px-4 py-2 text-right tabular-nums">{z.anzahlBelege}</td>
                                        <td className="px-4 py-2 text-right font-semibold tabular-nums">{formatBetrag(z.summe)} €</td>
                                    </tr>
                                ))}
                            </tbody>
                        </table>
                    </Card>
                </>
            )}
        </div>
    );
}
