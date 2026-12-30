import { cn } from '../../../lib/utils';
import { formatEur } from '../../../lib/dezimalZahl';
import { formatiereAlter, letzteBewegung } from '../bestellungenListe';
import { bestellwert } from '../geltendeBelege';
import type { DokumentenKette } from '../ketteTypen';

/** Klein unter dem Lieferanten: wann sich zuletzt etwas getan hat, in der Suche davor der Reiter. */
export function LetzteBewegung({ kette, heute, fundort }: { kette: DokumentenKette; heute: Date; fundort?: string }) {
    const alter = formatiereAlter(letzteBewegung(kette), heute);
    return (
        <p className="flex h-5 min-w-0 items-center gap-1.5 text-xs text-slate-500">
            {fundort && (
                <span data-fundort="" className="shrink-0 whitespace-nowrap rounded bg-slate-100 px-1.5 font-medium leading-5 text-slate-700">{fundort}</span>
            )}
            <span className="truncate" title={`Letzte Bewegung ${alter}`} data-kuerzung-erlaubt="">{fundort ? alter : `Letzte Bewegung ${alter}`}</span>
        </p>
    );
}

export function Betrag({ kette }: { kette: DokumentenKette }) {
    const wert = bestellwert(kette.dokumente);
    if (!wert) return <p className="shrink-0 whitespace-nowrap text-right text-xs leading-6 text-slate-500">Betrag unbekannt</p>;
    return <p className="shrink-0 whitespace-nowrap text-right text-[15px] font-semibold leading-6 tabular-nums text-slate-900">{formatEur(wert.betrag)}</p>;
}

/** Klein unter dem Betrag, woher er stammt. Fehlt irgendwo ein Betrag, steht das in Bernstein dabei. */
export function BetragHerkunft({ kette, className }: { kette: DokumentenKette; className?: string }) {
    const wert = bestellwert(kette.dokumente);
    if (!wert) return null;
    const fehlt = wert.fehlend === 0 ? '' : wert.fehlend === 1 ? '1 Betrag fehlt' : `${wert.fehlend} Beträge fehlen`;
    return (
        <p className={cn('min-w-0 text-right text-xs text-slate-500', className)} title={[wert.herkunft, fehlt].filter(Boolean).join(', ')} data-kuerzung-erlaubt="">
            {fehlt && <span className="font-medium text-amber-800">{fehlt}, </span>}
            {/* „1 Gutschrift“ bricht nicht zwischen Zahl und Wort um; mit „fehlt“ davor braucht es jeden Platz */}
            {fehlt ? wert.herkunft : wert.herkunft.replace(' Gutschrift', '\u00a0Gutschrift')}
        </p>
    );
}
