import { useState } from 'react';
import { Lock, Pencil, Printer, Trash2, Undo2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { SeitenPanel } from '../../components/ui/seiten-panel';
import { StatusChip } from '../../components/ui/status-chip';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { formatDatum } from '../../lib/datum';
import { formatEur } from '../../lib/dezimalZahl';
import { druckePdfAusUrl } from '../../lib/pdfDrucken';
import type { Beleg } from '../../types';
import { ladeKassenstand } from '../kasse/kasseApi';
import { AnhaengeInfo, BelegAnhaenge } from './BelegAnhaenge';
import { belegDateiUrl, type StornoAntwort } from './belegeApi';
import { belegName } from './belegName';
import { BelegVorschau } from './BelegVorschau';
import { StornoDialog, VerwerfenDialog } from './GrundDialoge';
import { zuordnungText } from './kostenziel';
import { laeuftUeberKasse } from './pruefen/kassenWirkung';
import { PLATZ_TEXT } from './pruefen/platz';

interface Props {
    beleg: Beleg;
    onClose: () => void;
    onBearbeiten: () => void;
    /** Buchung oder Dateien haben sich geändert; `schliessen` nach Storno und Verwerfen. */
    onGeaendert: (schliessen: boolean) => void;
}

/** Der Hinweis nach dem Storno nennt Rechnung und nächsten Schritt: lang genug zum Lesen und Merken. */
const HINWEIS_MS = 15_000;

const KASSE_ART: Partial<Record<Beleg['belegKategorie'], string>> = {
    KASSE_EINNAHME: 'Eingenommen', KASSE_AUSGABE: 'Ausgegeben', PRIVATEINLAGE: 'Eigenes Geld eingelegt', PRIVATENTNAHME: 'Privat entnommen',
};
const GEHT_RAUS: Beleg['belegKategorie'][] = ['KASSE_AUSGABE', 'PRIVATENTNAHME'];

function angaben(beleg: Beleg, bar: boolean): [string, string][] {
    const konto = beleg.sachkontoBezeichnung;
    return [
        [bar ? 'Datum' : 'Belegdatum', formatDatum(beleg.belegDatum) || 'fehlt'],
        ['Von / an wen', beleg.lieferantName || beleg.gegenpartei || ''],
        ['Art', bar ? KASSE_ART[beleg.belegKategorie] ?? '' : ''],
        ['Bezahlt', bar ? '' : beleg.zahlungsart ?? ''],
        ['Wofür', [konto, beleg.sachkontoNummer && `Konto ${beleg.sachkontoNummer}`].filter(Boolean).join(', ')],
        ['Projekt oder Kostenstelle', beleg.belegKategorie === 'KASSE_AUSGABE' || !bar ? beleg.zuordnung !== undefined ? zuordnungText(beleg.zuordnung) : '' : ''],
        ['MwSt', beleg.mwstSatz == null ? '' : `${beleg.mwstSatz} %${beleg.betragNetto == null ? '' : `, netto ${formatEur(beleg.betragNetto)}`}`],
        ['Steht in', !bar && beleg.platz ? PLATZ_TEXT[beleg.platz] : ''],
        ['Nummer auf dem Beleg', beleg.belegNummer ?? ''],
        ['Notiz', beleg.notiz ?? ''],
        ['Geprüft', beleg.validiertAm ? `${formatDatum(beleg.validiertAm)}${beleg.validiertVonName ? ` von ${beleg.validiertVonName}` : ''}` : ''],
    ].filter(([, wert]) => wert) as [string, string][];
}

/** Seitenfenster zu einer Buchung oder einem abgelegten Beleg: ansehen, Dateien anhängen, bearbeiten oder stornieren. */
export function BelegPanel({ beleg, onClose, onBearbeiten, onGeaendert }: Props) {
    const toast = useToast();
    const [frage, setFrage] = useState<'STORNO' | 'VERWERFEN' | null>(null);
    const bar = laeuftUeberKasse(beleg.belegKategorie);
    const storniert = beleg.storniertDurchBelegId != null;
    const gegenbuchung = beleg.stornoFuerBelegId != null;
    const verworfen = beleg.status === 'VERWORFEN';
    const betrag = beleg.betragBrutto ?? null;
    const zeichen = !bar || betrag === null ? '' : (GEHT_RAUS.includes(beleg.belegKategorie) ? '−' : '+');
    const istPdf = beleg.mimeType?.includes('pdf');

    const nachStorno = ({ hinweis }: StornoAntwort) => {
        setFrage(null);
        if (hinweis) toast.warning(hinweis, HINWEIS_MS);
        ladeKassenstand().then(
            ({ saldo }) => toast.success(bar ? `Buchung storniert. In der Kasse sind jetzt ${formatEur(saldo)}.` : 'Buchung storniert.'),
            () => toast.success('Buchung storniert.'),
        ).finally(() => onGeaendert(true));
    };

    return (
        <SeitenPanel offen onOffenChange={(offen) => { if (!offen) onClose(); }} titel={belegName(beleg)}
            untertitel={[beleg.laufendeNummer != null && `Nr. ${beleg.laufendeNummer}`, beleg.beschreibung !== belegName(beleg) && beleg.beschreibung].filter(Boolean).join(', ') || undefined}
            fuss={verworfen ? undefined : (
                <>
                    <Button variant="outline" className="min-h-11 lg:min-h-10" onClick={onBearbeiten}><Pencil className="h-4 w-4" aria-hidden="true" />Bearbeiten</Button>
                    {beleg.festgeschrieben
                        ? !storniert && !gegenbuchung && <Button variant="ghost" className="min-h-11 text-red-700 hover:bg-red-50 hover:text-red-800 lg:min-h-10" onClick={() => setFrage('STORNO')}><Undo2 className="h-4 w-4" aria-hidden="true" />Stornieren</Button>
                        : <Button variant="ghost" className="min-h-11 text-red-700 hover:bg-red-50 hover:text-red-800 lg:min-h-10" onClick={() => setFrage('VERWERFEN')}><Trash2 className="h-4 w-4" aria-hidden="true" />Verwerfen</Button>}
                </>
            )}>
            <div className="space-y-5">
                <div className="flex flex-wrap items-center justify-between gap-2">
                    <p className="text-2xl font-semibold tabular-nums text-slate-900">{betrag === null ? 'Betrag fehlt' : `${zeichen}${zeichen && '\u00a0'}${formatEur(betrag)}`}</p>
                    {verworfen ? <StatusChip art="neutral" symbol={Trash2}>Verworfen</StatusChip>
                        : storniert ? <StatusChip art="neutral" symbol={Undo2}>Storniert</StatusChip>
                        : gegenbuchung ? <StatusChip art="neutral" symbol={Undo2}>Gegenbuchung</StatusChip>
                        : beleg.festgeschrieben ? <StatusChip art="neutral" symbol={Lock}>Fest gebucht</StatusChip> : null}
                </div>
                {beleg.stornoGrund && <p className="rounded-lg bg-slate-100 p-3 text-sm text-slate-700">{storniert ? 'Eine Gegenbuchung hebt diese Buchung auf.' : 'Hebt eine frühere Buchung auf.'} Grund: {beleg.stornoGrund}</p>}
                <dl className="divide-y divide-slate-100 text-sm">
                    {angaben(beleg, bar).map(([name, wert]) => (
                        <div key={name} className="flex justify-between gap-4 py-2"><dt className="shrink-0 text-slate-600">{name}</dt><dd className="min-w-0 break-words text-right font-medium text-slate-900">{wert}</dd></div>
                    ))}
                </dl>
                {beleg.mimeType && (
                    <section aria-label="Beleg" className="space-y-2">
                        <div className="flex items-center justify-between gap-2">
                            <h3 className="text-sm font-semibold text-slate-900">Beleg</h3>
                            {istPdf && <Button variant="ghost" size="sm" className="max-lg:min-h-11" onClick={() => druckePdfAusUrl(belegDateiUrl(beleg.id)).catch((err: unknown) => toast.error(fehlerText(err, 'Der Beleg konnte nicht gedruckt werden.')))}><Printer className="h-4 w-4" aria-hidden="true" />Drucken</Button>}
                        </div>
                        <BelegVorschau url={belegDateiUrl(beleg.id)} mimeType={beleg.mimeType} dateiname={beleg.originalDateiname} className="h-80 w-full" />
                    </section>
                )}
                <section aria-label="Dateien dazu" className="space-y-2">
                    <h3 className="flex items-center gap-1 text-sm font-semibold text-slate-900">Weitere Dateien <AnhaengeInfo /></h3>
                    <BelegAnhaenge belegId={beleg.id} anhaenge={beleg.anhaenge ?? []} onAngehaengt={() => onGeaendert(false)} />
                </section>
            </div>
            {frage === 'STORNO' && <StornoDialog belegId={beleg.id} name={beleg.beschreibung || belegName(beleg)} betrag={betrag} onClose={() => setFrage(null)} onStorniert={nachStorno} />}
            {frage === 'VERWERFEN' && <VerwerfenDialog belegId={beleg.id} name={beleg.beschreibung || belegName(beleg)} onClose={() => setFrage(null)} onVerworfen={() => { setFrage(null); toast.success('Beleg verworfen.'); onGeaendert(true); }} />}
        </SeitenPanel>
    );
}
