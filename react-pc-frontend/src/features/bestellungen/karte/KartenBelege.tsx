import { useId, useMemo, useState } from 'react';
import { ChevronDown, ChevronUp } from 'lucide-react';
import { formatDatum } from '../../../lib/datum';
import { formatEur } from '../../../lib/dezimalZahl';
import { cn } from '../../../lib/utils';
import { BELEG_ICONS } from '../belegIcons';
import { SICHTBARE_BELEGE, neuesteZuerst } from '../belegReihenfolge';
import { ArtikelKnopf, DokumentPositionenListe } from '../DokumentPositionenAufklappen';
import { kannPositionenHaben } from '../dokumentPositionen';
import type { KetteDokument } from '../ketteTypen';
import { KETTEN_LABELS, alsKettenTyp, belegTitel } from '../kettenLinieLogik';

/** Artikel eines Belegs in der Karte: erst fünf, dann alle. */
export function BelegArtikel({ dokument, id }: { dokument: KetteDokument; id: string }) {
    return (
        <DokumentPositionenListe id={id} dokumentId={dokument.id} darstellung="zeilen" zuerst={5}
            className="mb-2 rounded-md border border-slate-200 bg-white px-2 py-1" />
    );
}

function BelegZeile({ dokument, einzelnAbgelegt, onOeffnen }: { dokument: KetteDokument; einzelnAbgelegt: boolean; onOeffnen: () => void }) {
    const [offen, setOffen] = useState(false);
    const bereichId = useId();
    const typ = alsKettenTyp(dokument.typ);
    const Icon = BELEG_ICONS[typ];
    const datum = formatDatum(dokument.dokumentDatum) || (formatDatum(dokument.eingangsDatum) && `${formatDatum(dokument.eingangsDatum)} Eingang`) || 'Ohne Datum';
    const angaben = [
        datum,
        dokument.betragBrutto != null && Number.isFinite(dokument.betragBrutto) ? formatEur(dokument.betragBrutto) : null,
        typ === 'AUFTRAGSBESTAETIGUNG' && formatDatum(dokument.liefertermin) ? `Lieferung ${formatDatum(dokument.liefertermin)}` : null,
        einzelnAbgelegt ? 'abgelegt' : null,
    ].filter(Boolean).join(' · ');
    return (
        <li>
            <div className="flex h-12 items-center gap-1">
                <button
                    type="button"
                    onClick={onOeffnen}
                    disabled={!dokument.pdfUrl}
                    title={`${belegTitel(dokument)}\n${angaben}${dokument.pdfUrl ? '' : '\nKeine Vorschau vorhanden'}`}
                    className="flex min-w-0 flex-1 cursor-pointer items-start gap-2 rounded-md px-1.5 py-1 text-left transition-colors hover:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500 disabled:cursor-not-allowed disabled:hover:bg-transparent"
                >
                    <Icon className={cn('mt-0.5 h-4 w-4 shrink-0', typ === 'RECHNUNG' ? 'text-emerald-600' : 'text-slate-400')} aria-hidden="true" />
                    <span className="min-w-0 flex-1">
                        <span className={cn('block truncate text-sm leading-5', einzelnAbgelegt ? 'text-slate-500' : 'text-slate-800')} data-kuerzung-erlaubt="">
                            <span className="font-medium">{KETTEN_LABELS[typ]}</span>{' '}{dokument.dokumentNummer}
                        </span>{' '}
                        <span className="block truncate text-xs leading-4 tabular-nums text-slate-500" data-kuerzung-erlaubt="">{angaben}</span>
                    </span>
                </button>
                {kannPositionenHaben(typ) && (
                    <ArtikelKnopf anzahl={dokument.positionenAnzahl ?? null} offen={offen} onUmschalten={() => setOffen(v => !v)}
                        dokumentName={belegTitel(dokument)} bereichId={bereichId} className="shrink-0" />
                )}
            </div>
            {offen && <BelegArtikel dokument={dokument} id={bereichId} />}
        </li>
    );
}

interface Props {
    dokumente: KetteDokument[];
    onOeffnen: (dokument: KetteDokument) => void;
}

/** Zone „Belege“: neuester oben, zwei sichtbar, der Rest zum Aufklappen. Geschlossen immer gleich hoch. */
export function KartenBelege({ dokumente, onOeffnen }: Props) {
    const [alle, setAlle] = useState(false);
    const listenId = useId();
    const sortiert = useMemo(() => neuesteZuerst(dokumente), [dokumente]);
    const weitere = sortiert.length - SICHTBARE_BELEGE;
    // Sind alle Belege abgelegt, sagt das schon der Abschluss der Karte
    const gemischt = dokumente.some(d => !d.ausgeblendet);
    const Pfeil = alle ? ChevronUp : ChevronDown;
    return (
        <div className="min-h-[7.75rem]">
            <ul id={listenId} aria-label="Belege der Bestellung">
                {(alle ? sortiert : sortiert.slice(0, SICHTBARE_BELEGE)).map(dok => (
                    <BelegZeile key={dok.id} dokument={dok} einzelnAbgelegt={gemischt && dok.ausgeblendet === true} onOeffnen={() => onOeffnen(dok)} />
                ))}
            </ul>
            {weitere > 0 && (
                <button
                    type="button"
                    aria-expanded={alle}
                    aria-controls={listenId}
                    onClick={() => setAlle(v => !v)}
                    className="flex h-7 cursor-pointer items-center gap-1 rounded px-1.5 text-xs font-medium text-slate-600 transition-colors hover:text-rose-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                >
                    <Pfeil className="h-3.5 w-3.5" aria-hidden="true" />
                    {alle ? 'Weniger Belege' : weitere === 1 ? '1 weiterer Beleg' : `${weitere} weitere Belege`}
                </button>
            )}
        </div>
    );
}
