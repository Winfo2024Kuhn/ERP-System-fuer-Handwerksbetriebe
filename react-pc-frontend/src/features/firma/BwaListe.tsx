import { useState } from 'react';
import { FileText } from 'lucide-react';
import { cn } from '../../lib/utils';
import { BwaHochladenKnopf } from '../bwa/BwaHochladenKnopf';
import { BwaZeilenDialog } from '../bwa/BwaZeilenDialog';
import { bwaTitel, dokumentArtText, leseQuelleText } from '../bwa/bwaFormat';
import { BwaListeInfo } from '../bwa/bwaInfos';
import type { Bwa } from '../bwa/bwaTypen';
import { formatEur } from '../../lib/dezimalZahl';
import { UnterlagenFilter } from './UnterlagenFilter';
import { trefferText } from './firmaHilfen';
import type { useSteuerberaterUnterlagen } from './useSteuerberaterUnterlagen';

interface Props {
    unterlagen: ReturnType<typeof useSteuerberaterUnterlagen>;
}

/** Unterreiter „BWA / Auswertungen“: Dateien des Jahres, Hochladen, Zeilen ansehen und ändern. */
export function BwaListe({ unterlagen }: Props) {
    const { bwaListe } = unterlagen;
    const [offen, setOffen] = useState<number | null>(null);
    const neuLaden = () => { unterlagen.ladeBwaNeu(); void unterlagen.ladeJahre(); };
    return (
        <div className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-1.5">
                    <h3 className="text-lg font-semibold text-slate-900">BWA und Auswertungen</h3>
                    <BwaListeInfo />
                </div>
                <BwaHochladenKnopf jahr={unterlagen.jahr} onHochgeladen={bwa => { neuLaden(); setOffen(bwa.id); }} />
            </div>
            <UnterlagenFilter
                jahr={unterlagen.jahr}
                verfuegbareJahre={unterlagen.verfuegbareJahre}
                onJahr={unterlagen.setJahr}
                anzahlText={trefferText(bwaListe.length, 'Datei', 'Dateien')}
            />
            <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:grid-cols-3">
                {bwaListe.map(bwa => <BwaKarte key={bwa.id} bwa={bwa} onOeffnen={() => setOffen(bwa.id)} />)}
                {bwaListe.length === 0 && (
                    <div className="col-span-full rounded-lg border border-dashed border-slate-200 bg-slate-50 py-12 text-center text-slate-500">
                        Für {unterlagen.jahr} ist noch keine BWA abgelegt.
                    </div>
                )}
            </div>
            <BwaZeilenDialog bwaId={offen} onSchliessen={geaendert => { setOffen(null); if (geaendert) neuLaden(); }} />
        </div>
    );
}

function BwaKarte({ bwa, onOeffnen }: { bwa: Bwa; onOeffnen: () => void }) {
    return (
        <button
            type="button"
            onClick={onOeffnen}
            className="flex flex-col gap-3 rounded-lg border border-slate-200 bg-white p-4 text-left shadow-sm transition-colors hover:border-rose-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
        >
            <span className="flex w-full items-start justify-between gap-2">
                <span className="min-w-0">
                    <span className="block font-semibold text-slate-900">{bwaTitel(bwa)}</span>
                    <span className="block text-xs text-slate-500">{bwa.steuerberaterName || (bwa.herkunft === 'HAND' ? 'von Hand eingetragen' : 'hochgeladen')}</span>
                </span>
                <FileText aria-hidden="true" className="h-4 w-4 shrink-0 text-slate-400" />
            </span>
            <span className={cn(
                'w-fit rounded-full border px-2 py-0.5 text-xs font-medium',
                bwa.zaehltFuerStundensatz ? 'border-emerald-200 bg-emerald-50 text-emerald-800' : 'border-slate-200 bg-slate-50 text-slate-700',
            )}>
                {dokumentArtText(bwa.dokumentArt)}
            </span>
            <span className="mt-auto flex w-full items-baseline justify-between gap-2 border-t border-slate-100 pt-2 text-sm">
                <span className="text-slate-600">{leseQuelleText(bwa.leseQuelle)} · {bwa.anzahlZeilen} Kostenzeilen</span>
                <span className="font-medium tabular-nums text-slate-900">{formatEur(bwa.summeKosten)}</span>
            </span>
        </button>
    );
}
