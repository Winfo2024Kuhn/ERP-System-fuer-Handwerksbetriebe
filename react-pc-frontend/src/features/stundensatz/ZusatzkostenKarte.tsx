import { useState } from 'react';
import { Pencil, Plus, Trash2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { SchrittKarte, ZAHL_ZELLE } from './SchrittKarte';
import { ZusatzkostenDialog } from './ZusatzkostenDialog';
import { aendereZusatzkosten, legeZusatzkostenAn, loescheZusatzkosten } from './stundensatzApi';
import { ZusatzkostenInfo } from './stundensatzInfos';
import { formatEur } from '../../lib/dezimalZahl';
import type { StundensatzErgebnis, Zusatzkosten } from './stundensatzTypen';
import type { Speichere } from './useStundensatzDaten';

interface ZusatzkostenKarteProps {
    ergebnis: StundensatzErgebnis;
    speichere: Speichere;
}

/** Karte „Zusätzliche Kosten“: Kosten, die nirgends gebucht sind (anlegen, ändern, löschen). */
export function ZusatzkostenKarte({ ergebnis, speichere }: ZusatzkostenKarteProps) {
    const bestaetige = useConfirm();
    // undefined = Dialog zu, null = neu.
    const [offen, setOffen] = useState<Zusatzkosten | null | undefined>(undefined);
    const { jahr, zusatzkosten } = ergebnis;

    const loeschen = async (k: Zusatzkosten) => {
        const ok = await bestaetige({
            title: 'Kosten löschen',
            message: `„${k.bezeichnung}“ (${formatEur(k.betragJahr)} im Jahr) wird aus dem Rechner für ${jahr} gelöscht.`,
            confirmLabel: 'Kosten löschen',
            variant: 'danger',
        });
        if (ok) await speichere(() => loescheZusatzkosten(jahr, k.id), `„${k.bezeichnung}“ gelöscht.`);
    };

    return (
        <SchrittKarte
            titel="Zusätzliche Kosten"
            info={<ZusatzkostenInfo />}
            beschreibung="Kosten, die weder in der BWA noch in den Belegen stehen."
            aktionen={(
                <Button variant="outline" size="sm" onClick={() => setOffen(null)}>
                    <Plus aria-hidden="true" className="h-4 w-4" />
                    Kosten hinzufügen
                </Button>
            )}
        >
            {zusatzkosten.length === 0 ? (
                <p className="text-sm text-slate-500">Keine zusätzlichen Kosten eingetragen.</p>
            ) : (
                <table className="w-full text-sm">
                    <tbody>
                        {zusatzkosten.map(k => (
                            <tr key={k.id} aria-label={k.bezeichnung} className="border-b border-slate-100">
                                <td className="py-2 pr-4 text-slate-900">{k.bezeichnung}</td>
                                <td className={ZAHL_ZELLE}>{formatEur(k.betragJahr)}</td>
                                <td className="w-24 py-2 pl-4">
                                    <div className="flex justify-end gap-1">
                                        <button type="button" aria-label={`${k.bezeichnung} bearbeiten`} title="Bearbeiten" onClick={() => setOffen(k)}
                                            className="rounded p-1.5 text-slate-500 transition-colors hover:bg-rose-50 hover:text-rose-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                                            <Pencil aria-hidden="true" className="h-4 w-4" />
                                        </button>
                                        <button type="button" aria-label={`${k.bezeichnung} löschen`} title="Löschen" onClick={() => void loeschen(k)}
                                            className="rounded p-1.5 text-slate-500 transition-colors hover:bg-red-50 hover:text-red-600 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                                            <Trash2 aria-hidden="true" className="h-4 w-4" />
                                        </button>
                                    </div>
                                </td>
                            </tr>
                        ))}
                    </tbody>
                    <tfoot>
                        <tr>
                            <td className="pt-3 text-right font-semibold text-slate-900">Zusätzliche Kosten gesamt</td>
                            <td className={`${ZAHL_ZELLE} pt-3 font-semibold text-slate-900`}>{formatEur(ergebnis.zusatzkostenGesamt)}</td>
                            <td />
                        </tr>
                    </tfoot>
                </table>
            )}
            {offen !== undefined && (
                <ZusatzkostenDialog
                    kosten={offen}
                    onSpeichern={anfrage => speichere(
                        () => (offen ? aendereZusatzkosten(jahr, offen.id, anfrage) : legeZusatzkostenAn(jahr, anfrage)),
                        `„${anfrage.bezeichnung}“ gespeichert.`,
                    )}
                    onSchliessen={() => setOffen(undefined)}
                />
            )}
        </SchrittKarte>
    );
}
