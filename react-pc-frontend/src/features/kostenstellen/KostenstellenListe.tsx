import { Plus, Wallet, X } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { VerbindungsHinweis } from '../../components/ui/lade-anzeige';
import { KostenstelleKarte } from './KostenstelleKarte';
import { detailAdresse } from './adresse';
import type { KostenstelleAuswertung } from './kostenstellenTypen';

interface Props {
    /** Gefiltert und sortiert. */
    kostenstellen: KostenstelleAuswertung[];
    /** Gibt es im Zeitraum überhaupt Kostenstellen (vor Suche und Art)? */
    hatKostenstellen: boolean;
    gesamtKosten: number;
    zeitraum: { jahr: number; monat: number | null };
    jahrHeute: number;
    suche: string;
    laedt: boolean;
    fehler: string | null;
    onErneut: () => void;
    onFilterZuruecksetzen: () => void;
    /** Nur mit dem Recht „Kostenstellen verwalten“ gesetzt. */
    onNeu?: () => void;
    onBearbeiten?: (ks: KostenstelleAuswertung) => void;
    onLoeschen?: (ks: KostenstelleAuswertung) => void;
}

const RASTER = 'grid grid-cols-2 gap-4 xl:grid-cols-3 min-[1800px]:grid-cols-4';

function Platzhalter() {
    return (
        <div className={RASTER} role="status" aria-label="Kostenstellen werden geladen">
            {Array.from({ length: 6 }, (_, i) => (
                <Card key={i} className="space-y-3 p-4 motion-safe:animate-pulse" data-testid="kostenstelle-platzhalter">
                    <span className="block h-5 w-28 rounded bg-slate-200" />
                    <span className="block h-5 w-2/3 rounded bg-slate-200" />
                    <span className="block h-4 w-full rounded bg-slate-100" />
                    <span className="block h-7 w-32 rounded bg-slate-200" />
                    <span className="block h-4 w-3/4 rounded bg-slate-100" />
                </Card>
            ))}
        </div>
    );
}

/** Kacheln der Übersicht samt Laden, Fehler und den beiden Leer-Zuständen. */
export function KostenstellenListe(props: Props) {
    const { kostenstellen, hatKostenstellen, suche, onNeu } = props;
    if (props.laedt) return <Platzhalter />;
    if (props.fehler) {
        return (
            <Card className="flex justify-center px-4 py-12" role="alert">
                <VerbindungsHinweis text={props.fehler} onErneut={props.onErneut} />
            </Card>
        );
    }
    if (kostenstellen.length === 0) {
        return (
            <Card className="flex flex-col items-center gap-3 border-dashed px-4 py-12 text-center">
                <Wallet className="h-8 w-8 text-slate-400" aria-hidden="true" />
                {hatKostenstellen ? (
                    <>
                        <p className="font-medium text-slate-800">
                            {suche.trim() ? `Keine Kostenstelle passt zu „${suche.trim()}“.` : 'Keine Kostenstelle passt zum Filter.'}
                        </p>
                        <Button variant="outline" size="sm" onClick={props.onFilterZuruecksetzen}>
                            <X className="h-4 w-4" aria-hidden="true" />
                            Filter zurücksetzen
                        </Button>
                    </>
                ) : (
                    <>
                        <p className="font-medium text-slate-800">Noch keine Kostenstellen.</p>
                        {onNeu && (
                            <Button variant="outline" size="sm" onClick={onNeu}>
                                <Plus className="h-4 w-4" aria-hidden="true" />
                                Kostenstelle anlegen
                            </Button>
                        )}
                    </>
                )}
            </Card>
        );
    }
    return (
        <div className={RASTER}>
            {kostenstellen.map(ks => (
                <KostenstelleKarte
                    key={ks.id}
                    kostenstelle={ks}
                    gesamtKosten={props.gesamtKosten}
                    adresse={detailAdresse(ks.id, props.zeitraum, props.jahrHeute)}
                    onBearbeiten={props.onBearbeiten && (() => props.onBearbeiten?.(ks))}
                    onLoeschen={props.onLoeschen && (() => props.onLoeschen?.(ks))}
                />
            ))}
        </div>
    );
}
