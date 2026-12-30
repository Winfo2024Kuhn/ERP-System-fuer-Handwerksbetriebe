import { formatDatum } from '../../../../lib/datum';
import { BELEG_ICONS } from '../../belegIcons';
import { alsKettenTyp, belegTitel } from '../../kettenLinieLogik';
import type { NachweisDokument } from '../wareneingangTypen';

/** Papiere zur Lieferung. Ein Klick öffnet die Vorschau. */
export function DokumentListe({ dokumente, onOeffnen }: { dokumente: NachweisDokument[]; onOeffnen: (vorschau: { url: string; title: string }) => void }) {
    return (
        <ul className="grid gap-x-6 gap-y-2 sm:grid-cols-2">
            {dokumente.map(d => {
                const typ = alsKettenTyp(d.typ);
                const Symbol = BELEG_ICONS[typ];
                const titel = belegTitel({ typ, dokumentNummer: d.nummer });
                const { pdfUrl } = d;
                return (
                    <li key={`${d.typ}-${d.id}`} className="flex items-start gap-2 text-sm text-slate-700">
                        <Symbol aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
                        <span className="min-w-0 [overflow-wrap:anywhere]">
                            {pdfUrl
                                ? <button type="button" onClick={() => onOeffnen({ url: pdfUrl, title: titel })} className="cursor-pointer rounded text-left font-medium text-slate-800 underline decoration-slate-300 underline-offset-4 transition-colors hover:text-rose-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">{titel}</button>
                                : <span className="font-medium text-slate-800">{titel}</span>}
                            <span className="text-slate-500">{[formatDatum(d.datum), !pdfUrl && 'keine Datei'].filter(Boolean).map(t => ` · ${t}`).join('')}</span>
                        </span>
                    </li>
                );
            })}
        </ul>
    );
}
