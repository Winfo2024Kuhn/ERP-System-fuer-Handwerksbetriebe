import { zielAnzeige } from '../../../components/zuordnung/zuordnungAnteile';
import { formatEur } from '../../../lib/dezimalZahl';
import type { AufteilungsZiel, GutschriftOption } from '../ketteTypen';

const anzeige = (ziel: AufteilungsZiel) => zielAnzeige({
    projektId: ziel.projektId ?? undefined, projektName: ziel.projektName ?? undefined, projektAuftragsnummer: ziel.projektAuftragsnummer,
    projektKunde: ziel.projektKunde, kostenstelleName: ziel.kostenstelleName ?? undefined,
});

/** Wo die Gutschrift die Kosten senkt, mit Minus wie überall außerhalb der Eingabe, und was noch fehlt. */
export function GutschriftZiele({ option: { aufteilung, hinweis } }: { option: GutschriftOption }) {
    return (
        <>
            {aufteilung.length > 0 && (
                <ul aria-label="Aufteilung der Gutschrift" className="mt-1 space-y-1">
                    {aufteilung.map(ziel => (
                        <li key={`${ziel.projektId ?? ''}-${ziel.kostenstelleId ?? ''}`} className="flex items-baseline justify-between gap-4">
                            <span className="min-w-0 break-words text-slate-800">{anzeige(ziel)}</span>
                            <span className="shrink-0 whitespace-nowrap font-medium tabular-nums text-slate-900">{formatEur(-Math.abs(ziel.betrag))}</span>
                        </li>
                    ))}
                </ul>
            )}
            {hinweis && <p className="mt-1 text-[13px] leading-5 text-amber-800">{hinweis}</p>}
        </>
    );
}
