import { useId } from 'react';
import { Link2, Loader2, Search } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { belegText, preisText, vorschlagText, type OffeneArtikelnummer } from './offeneArtikelnummern';

interface Props {
    eintrag: OffeneArtikelnummer;
    /** Diese Zeile wird gerade gesendet: alle Knöpfe gesperrt. */
    sendet: boolean;
    onZuordnen: (artikelId: number) => void;
    onWaehlen: () => void;
    onIgnorieren: () => void;
}

/**
 * Eine Position aus den Belegen des Lieferanten, deren Nummer keinem Artikel
 * zugeordnet ist. Links was der Lieferant schreibt, rechts der Vorschlag und die Knöpfe.
 */
export function ArtikelnummerZeile({ eintrag, sendet, onZuordnen, onWaehlen, onIgnorieren }: Props) {
    const titelId = useId();
    const { vorschlag } = eintrag;
    return (
        <li
            aria-labelledby={titelId}
            aria-busy={sendet}
            className="grid grid-cols-1 xl:grid-cols-[minmax(0,1fr)_auto] gap-x-6 gap-y-3 px-4 py-3"
        >
            <div className="min-w-0">
                <p className="flex flex-wrap items-baseline gap-x-2">
                    <span id={titelId} className="font-mono text-sm font-medium text-slate-900 [overflow-wrap:anywhere]">Nr. {eintrag.externeArtikelnummer}</span>
                    <span className="min-w-0 text-sm text-slate-700 [overflow-wrap:anywhere]">{eintrag.bezeichnung}</span>
                </p>
                <p className="mt-1 text-sm text-slate-500 [overflow-wrap:anywhere]">
                    <span className="font-medium text-slate-900 tabular-nums">{preisText(eintrag)}</span>
                    <span aria-hidden="true"> · </span>
                    <span>{belegText(eintrag)}</span>
                </p>
            </div>
            <div className="min-w-0 flex flex-col gap-2 xl:items-end xl:max-w-md">
                <p className="text-sm text-slate-700 xl:text-right [overflow-wrap:anywhere]">
                    {vorschlag ? vorschlagText(vorschlag) : <span className="text-slate-500">Kein passender Artikel gefunden.</span>}
                </p>
                <div className="flex flex-wrap items-center gap-2 xl:justify-end">
                    {vorschlag && (
                        <Button size="sm" disabled={sendet} onClick={() => onZuordnen(vorschlag.artikelId)}>
                            {sendet ? <Loader2 className="w-4 h-4 motion-safe:animate-spin" aria-hidden="true" /> : <Link2 className="w-4 h-4" aria-hidden="true" />}
                            Zuordnen
                        </Button>
                    )}
                    <Button size="sm" variant="outline" disabled={sendet} onClick={onWaehlen}>
                        <Search className="w-4 h-4" aria-hidden="true" />
                        {vorschlag ? 'Anderen Artikel wählen …' : 'Artikel wählen …'}
                    </Button>
                    <Button size="sm" variant="ghost" disabled={sendet} onClick={onIgnorieren} className="text-slate-600 hover:text-slate-900 hover:bg-slate-100">
                        Ignorieren
                    </Button>
                </div>
            </div>
        </li>
    );
}
