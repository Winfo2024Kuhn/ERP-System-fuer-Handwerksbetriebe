import { formatDatum } from '../../../lib/datum';
import { belegBetrag } from '../belegAngaben';
import type { KetteDokument } from '../ketteTypen';
import type { BelegReiterWahl } from '../vergleich/BelegReiter';
import { BelegPdf, BelegSpalte } from '../vergleich/BelegSpalte';
import { belegKurz } from './vorschlagTexte';

interface Props {
    titel: 'Neue AB' | 'Alte AB';
    ab: KetteDokument | null;
    /** Steht mehr als eine AB zur Wahl: Reiter statt der Nummer im Kopf. */
    reiter?: BelegReiterWahl<KetteDokument>;
    /** Solange noch keine AB gewählt ist. */
    hinweis?: string;
}

/** Eine Auftragsbestätigung im Vergleich: Nummer, Datum und Betrag im Kopf, darunter das PDF. */
export function AbSpalte({ titel, ab, reiter, hinweis }: Props) {
    const angaben = ab && [formatDatum(ab.dokumentDatum), belegBetrag(ab)].filter(Boolean).join(' · ');
    const kopf = (
        <>
            {!reiter && ab && <span className="min-w-0 truncate text-sm font-medium text-slate-900" title={belegKurz(ab)} data-kuerzung-erlaubt="">{belegKurz(ab)}</span>}
            {angaben && <span className="ml-auto shrink-0 whitespace-nowrap pl-2 text-sm tabular-nums text-slate-600">{angaben}</span>}
        </>
    );
    return (
        <BelegSpalte titel={titel} reiter={reiter} kopf={kopf}>
            <BelegPdf pdfUrl={ab?.pdfUrl} leerText={<span className="text-slate-600">{ab ? 'Zu diesem Dokument gibt es keine Vorschau.' : hinweis}</span>} />
        </BelegSpalte>
    );
}
