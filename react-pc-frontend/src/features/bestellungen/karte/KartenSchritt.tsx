import { useId, useState } from 'react';
import { AlertCircle, Archive, CheckCircle2, Clock, FileText, FolderOpen, Receipt, type LucideIcon } from 'lucide-react';
import { StatusChip } from '../../../components/ui/status-chip';
import { formatEur } from '../../../lib/dezimalZahl';
import { cn } from '../../../lib/utils';
import { RechnungGefundenInfo } from '../bestellungenInfos';
import { ArtikelKnopf } from '../DokumentPositionenAufklappen';
import type { KetteDokument } from '../ketteTypen';
import { belegTitel } from '../kettenLinieLogik';
import type { NaechsterSchritt } from '../naechsterSchritt';
import { BelegArtikel } from './KartenBelege';

const SYMBOL: Record<NaechsterSchritt['art'], LucideIcon> = {
    'rechnung-gefunden': Receipt,
    warten: Clock,
    ueberfaellig: AlertCircle,
    zuordnen: FolderOpen,
    angebot: FileText,
    abschluss: CheckCircle2,
};
const TON = {
    neutral: { flaeche: 'border-slate-200 bg-slate-50', symbol: 'text-slate-500' },
    achtung: { flaeche: 'border-amber-200 bg-amber-50', symbol: 'text-amber-700' },
    gut: { flaeche: 'border-emerald-200 bg-emerald-50', symbol: 'text-emerald-700' },
};

/** Die gefundene Rechnung: Klick zeigt das PDF, „4 Artikel“ klappt die Liste darunter auf. */
function GefundeneRechnung({ rechnung, detail, onOeffnen }: { rechnung: KetteDokument; detail: string; onOeffnen: () => void }) {
    const [offen, setOffen] = useState(false);
    const bereichId = useId();
    const titel = belegTitel(rechnung);
    const betrag = rechnung.betragBrutto != null && Number.isFinite(rechnung.betragBrutto) ? formatEur(rechnung.betragBrutto) : null;
    return (
        <>
            <div className="flex h-7 items-center justify-between gap-2 text-sm">
                <button
                    type="button"
                    onClick={onOeffnen}
                    disabled={!rechnung.pdfUrl}
                    aria-label={`${titel} ansehen`}
                    title={rechnung.pdfUrl ? `${titel} ansehen` : 'Keine Vorschau vorhanden'}
                    className="min-w-0 cursor-pointer truncate rounded font-semibold text-rose-700 underline underline-offset-2 hover:text-rose-800 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:cursor-not-allowed disabled:text-slate-800 disabled:no-underline"
                    data-kuerzung-erlaubt=""
                >
                    {rechnung.dokumentNummer || rechnung.dateiname}
                </button>
                {betrag && <span className="mr-auto shrink-0 tabular-nums text-slate-700">{betrag}</span>}
                <ArtikelKnopf anzahl={rechnung.positionenAnzahl ?? null} offen={offen} onUmschalten={() => setOffen(v => !v)}
                    dokumentName={titel} bereichId={bereichId} />
            </div>
            {offen && <BelegArtikel dokument={rechnung} id={bereichId} />}
            <p className="line-clamp-2 break-words text-xs leading-4 text-slate-600" title={detail} data-kuerzung-erlaubt="">{detail}</p>
        </>
    );
}

interface Props {
    schritt: NaechsterSchritt;
    /** Nur bei „Rechnung gefunden“. */
    rechnung?: KetteDokument;
    onOeffnen: (dokument: KetteDokument) => void;
}

/** Zone „Nächster Schritt“ (bei Vergangenem: „Abschluss“). Steht auf jeder Karte an derselben Stelle. */
export function KartenSchritt({ schritt, rechnung, onOeffnen }: Props) {
    const Symbol = schritt.art === 'abschluss' && schritt.ton === 'neutral' ? Archive : SYMBOL[schritt.art];
    const ton = TON[schritt.ton];
    const gefunden = schritt.art === 'rechnung-gefunden' && rechnung;
    return (
        <section aria-label={schritt.art === 'abschluss' ? 'Abschluss' : 'Nächster Schritt'} className={cn('min-h-28 rounded-lg border p-2.5', ton.flaeche)}>
            <div className="flex h-6 items-center gap-1.5">
                <Symbol className={cn('h-4 w-4 shrink-0', ton.symbol)} aria-hidden="true" />
                <p className="min-w-0 truncate text-sm font-semibold text-slate-900" title={schritt.titel} data-kuerzung-erlaubt="">{schritt.titel}</p>
                {gefunden && (
                    <>
                        <RechnungGefundenInfo />
                        <span className="ml-auto shrink-0 whitespace-nowrap">
                            {schritt.pruefen
                                ? <StatusChip art="achtung" symbol={AlertCircle}>Bitte prüfen</StatusChip>
                                : <StatusChip art="gut" symbol={CheckCircle2}>Passt sicher</StatusChip>}
                        </span>
                    </>
                )}
            </div>
            {gefunden
                ? <GefundeneRechnung rechnung={rechnung} detail={schritt.detail} onOeffnen={() => onOeffnen(rechnung)} />
                : <p className="mt-1 line-clamp-3 break-words text-sm leading-5 text-slate-600" title={schritt.detail} data-kuerzung-erlaubt="">{schritt.detail}</p>}
        </section>
    );
}
