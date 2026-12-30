import { useId, useState, type ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { StatusChip } from '../../../components/ui/status-chip';
import { formatDatum } from '../../../lib/datum';
import { cn } from '../../../lib/utils';
import { StandSchild } from '../wareneingang/StandSchild';
import { lieferungPfad } from '../wareneingang/lieferungPfad';
import { belegBetrag } from '../belegAngaben';
import { BELEG_ICONS } from '../belegIcons';
import { ArtikelKnopf, DokumentPositionenListe } from '../DokumentPositionenAufklappen';
import type { KetteDokument } from '../ketteTypen';
import { alsKettenTyp, belegTitel } from '../kettenLinieLogik';

/** Wie viele Artikel zuerst; der Rest steht hinter „Alle … anzeigen“. */
const ARTIKEL_ZUERST = 5;

interface Props {
    dokument: KetteDokument;
    onOeffnen: (dokument: KetteDokument) => void;
    /** Gilt nicht mehr, weil es eine neuere Fassung gibt. */
    alteVersion?: boolean;
    /** „abgelegt“ nur, wenn andere Belege der Bestellung noch offen sind. */
    abgelegt?: boolean;
    /** Bei einer Gutschrift: „zu Rechnung RE-4711“. */
    gehoertZu?: string;
    artikelOffen?: boolean;
    children?: ReactNode;
}

/** Ein Beleg mit vollem Namen, Datum und Betrag; die Artikel klappen direkt darunter auf und laden erst dann. */
export function BelegEintrag({ dokument, onOeffnen, alteVersion = false, abgelegt = false, gehoertZu, artikelOffen = false, children }: Props) {
    const [offen, setOffen] = useState(artikelOffen);
    const bereichId = useId();
    const titel = belegTitel(dokument);
    const Icon = BELEG_ICONS[alsKettenTyp(dokument.typ)];
    const eingang = formatDatum(dokument.eingangsDatum);
    const termin = formatDatum(dokument.liefertermin);
    const angaben = [
        formatDatum(dokument.dokumentDatum) || (eingang && `${eingang} Eingang`) || 'Ohne Datum',
        belegBetrag(dokument), gehoertZu, termin && `Liefertermin ${termin}`, abgelegt && 'abgelegt',
    ].filter(Boolean).join(' · ');
    return (
        <div className={cn('flex gap-3', alteVersion && 'ml-7')}>
            {!alteVersion && <Icon className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />}
            <div className="min-w-0 flex-1">
                <div className="flex items-start justify-between gap-3">
                    <div className="flex min-w-0 flex-wrap items-center gap-x-2 gap-y-1">
                        <button
                            type="button"
                            onClick={() => onOeffnen(dokument)}
                            disabled={!dokument.pdfUrl}
                            title={dokument.pdfUrl ? undefined : 'Keine Vorschau vorhanden'}
                            className={cn(
                                'min-w-0 cursor-pointer rounded text-left text-sm underline decoration-slate-300 underline-offset-4 transition-colors [overflow-wrap:anywhere] hover:text-rose-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:cursor-default disabled:no-underline disabled:hover:text-slate-800',
                                alteVersion ? 'text-slate-500' : 'font-medium text-slate-800',
                            )}
                        >
                            {titel}
                        </button>
                        {dokument.lieferungStand && <StandSchild stand={dokument.lieferungStand} />}
                        {alteVersion && <StatusChip art="neutral">Alte Version</StatusChip>}
                    </div>
                    <ArtikelKnopf anzahl={dokument.positionenAnzahl ?? null} offen={offen} onUmschalten={() => setOffen(v => !v)} dokumentName={titel} bereichId={bereichId} className="-my-0.5 -mr-1.5 shrink-0" />
                </div>
                <p className="mt-1 text-[13px] leading-5 tabular-nums text-slate-500 [overflow-wrap:anywhere]">{angaben}</p>
                {dokument.lieferungStand && (
                    <Link to={lieferungPfad(dokument.id)} aria-label={`Lieferung ansehen (${titel})`}
                        className="mt-1 inline-block rounded text-[13px] font-medium leading-5 text-rose-700 underline underline-offset-2 transition-colors hover:text-rose-900 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                        Lieferung ansehen
                    </Link>
                )}
                {children}
                {offen && (
                    <DokumentPositionenListe id={bereichId} dokumentId={dokument.id} darstellung="zeilen" zuerst={ARTIKEL_ZUERST}
                        className="mt-2 rounded-lg border border-slate-200 bg-white px-3 py-1.5" />
                )}
            </div>
        </div>
    );
}
