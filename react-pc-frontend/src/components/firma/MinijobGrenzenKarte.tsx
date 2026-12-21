import { useState } from 'react';
import { AlertTriangle, Edit2, Plus, RefreshCw, Trash2 } from 'lucide-react';
import { Button } from '../ui/button';
import { Card } from '../ui/card';
import { useConfirm } from '../ui/confirm-dialog';
import { HintergrundInfo } from '../ui/info-button';
import { LadeAnzeige } from '../ui/lade-anzeige';
import { useToast } from '../ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { formatDatum } from '../../lib/datum';
import { formatEur } from '../../lib/dezimalZahl';
import { formatDecimalInput } from '../../lib/numberInput';
import { grenzeLoeschenText, loescheMinijobGrenze, type MinijobGrenze, type MinijobGrenzeEntwurf } from '../../features/mitarbeiter/minijobGrenzen';
import { useMinijobGrenzen } from '../../features/mitarbeiter/useMinijobGrenzen';
import { MinijobGrenzeDialog } from './MinijobGrenzeDialog';

const naechsterJanuar = () => `${new Date().getFullYear() + 1}-01-01`;

/** Firma → Lohn-Stammdaten → „Minijob-Grenze“: Liste mit Eintragen, Ändern, Löschen. */
export function MinijobGrenzenKarte() {
    const { zustand, neuLaden } = useMinijobGrenzen();
    const [entwurf, setEntwurf] = useState<MinijobGrenzeEntwurf | null>(null);

    return (
        <div className="space-y-3">
            <div className="flex items-center justify-between gap-4">
                <p className="flex items-center gap-1 text-sm text-slate-500">
                    <span className="font-semibold text-slate-900">Minijob-Grenze</span>
                    <MinijobGrenzeInfo />
                    <span>Höchstbetrag im Monat für Minijobs, je ab dem Datum, ab dem er gilt.</span>
                </p>
                <Button onClick={() => setEntwurf({ gueltigAb: naechsterJanuar(), betrag: '' })}>
                    <Plus aria-hidden="true" className="mr-2 h-4 w-4" />Grenze eintragen
                </Button>
            </div>
            <Card className="overflow-hidden p-0">
                {zustand.art === 'laedt' && <div className="p-4"><LadeAnzeige text="Minijob-Grenzen werden geladen …" /></div>}
                {zustand.art === 'fehler' && (
                    <div className="flex flex-wrap items-center justify-between gap-3 p-4">
                        <p className="flex items-center gap-2 text-sm text-slate-700"><AlertTriangle aria-hidden="true" className="h-4 w-4 text-amber-600" />{zustand.meldung}</p>
                        <Button variant="outline" size="sm" onClick={neuLaden}><RefreshCw aria-hidden="true" className="mr-2 h-4 w-4" />Erneut laden</Button>
                    </div>
                )}
                {zustand.art === 'fertig' && (
                    <GrenzenTabelle
                        grenzen={zustand.grenzen}
                        onAendern={g => setEntwurf({ id: g.id, gueltigAb: g.gueltigAb, betrag: formatDecimalInput(g.betragMonat) })}
                        onGeloescht={neuLaden}
                    />
                )}
            </Card>
            {entwurf && (
                <MinijobGrenzeDialog
                    entwurf={entwurf}
                    onSchliessen={() => setEntwurf(null)}
                    onGespeichert={() => { setEntwurf(null); neuLaden(); }}
                />
            )}
        </div>
    );
}

function GrenzenTabelle({ grenzen, onAendern, onGeloescht }: { grenzen: MinijobGrenze[]; onAendern: (g: MinijobGrenze) => void; onGeloescht: () => void }) {
    const confirm = useConfirm();
    const toast = useToast();
    const [loescht, setLoescht] = useState<number | null>(null);

    const loeschen = async (grenze: MinijobGrenze) => {
        const ok = await confirm({ title: 'Minijob-Grenze löschen?', message: grenzeLoeschenText(grenze), confirmLabel: 'Grenze löschen', variant: 'danger' });
        if (!ok) return;
        setLoescht(grenze.id);
        try {
            await loescheMinijobGrenze(grenze.id);
            toast.success(`Minijob-Grenze ab ${formatDatum(grenze.gueltigAb)} gelöscht.`);
            onGeloescht();
        } catch (err) {
            toast.error(fehlerText(err, 'Die Minijob-Grenze konnte nicht gelöscht werden.'));
        } finally {
            setLoescht(null);
        }
    };

    if (grenzen.length === 0) {
        return <p className="px-4 py-6 text-center text-sm text-slate-500">Noch keine Minijob-Grenze eingetragen. Ohne Grenze bekommen Mitarbeiter mit Lohn „Minijob-Grenze“ keinen Betrag.</p>;
    }
    const sortiert = [...grenzen].sort((a, b) => b.gueltigAb.localeCompare(a.gueltigAb));
    return (
        <table className="w-full text-sm">
            <thead className="bg-slate-50 text-slate-600">
                <tr>
                    <th scope="col" className="px-4 py-2 text-left font-semibold">Gültig ab</th>
                    <th scope="col" className="px-4 py-2 text-right font-semibold">Betrag im Monat</th>
                    <th scope="col" className="px-4 py-2 text-right font-semibold">Aktionen</th>
                </tr>
            </thead>
            <tbody>
                {sortiert.map(g => {
                    const datum = formatDatum(g.gueltigAb);
                    return (
                        <tr key={g.id} className="border-t border-slate-100">
                            <td className="px-4 py-2 font-medium text-slate-900">{datum}</td>
                            <td className="px-4 py-2 text-right tabular-nums text-slate-900">{formatEur(g.betragMonat)}</td>
                            <td className="px-4 py-2 text-right">
                                <Button variant="ghost" size="sm" aria-label={`Minijob-Grenze ab ${datum} bearbeiten`} title="Bearbeiten" onClick={() => onAendern(g)}><Edit2 className="h-4 w-4" /></Button>
                                <Button variant="ghost" size="sm" aria-label={`Minijob-Grenze ab ${datum} löschen`} title="Löschen" disabled={loescht === g.id} onClick={() => void loeschen(g)} className="text-red-600 hover:text-red-700"><Trash2 className="h-4 w-4" /></Button>
                            </td>
                        </tr>
                    );
                })}
            </tbody>
        </table>
    );
}

const MinijobGrenzeInfo = () => (
    <HintergrundInfo
        titel="Minijob-Grenze"
        hintergrund="Die Minijob-Grenze ändert sich mit dem Mindestlohn, meist zum 1. Januar. Ab dem eingetragenen Datum gilt der neue Betrag."
        wirkung="Alle Mitarbeiter mit Lohn „Minijob-Grenze“ bekommen ab dann den neuen Betrag, im Stundensatz-Rechner und in der Ehegattengehalt-Automatik. Frühere Monate rechnen weiter mit dem alten Betrag."
    />
);
