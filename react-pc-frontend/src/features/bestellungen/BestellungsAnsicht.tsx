import { Card } from '../../components/ui/card';
import { TAB_NAME } from './bestellungenTabs';
import { BestellungsKarte } from './karte/BestellungsKarte';
import { BestellungsZeile } from './liste/BestellungsZeile';
import type { BestellungAmOrt, BestellungsUmfeld, EineBestellung } from './umfeld';
import type { Ansicht } from './useAnsicht';

/** `items-start`: Klappt eine Karte auf, bleiben die Nachbarn, wie sie sind. */
const RASTER = 'grid grid-cols-1 items-start gap-6 md:grid-cols-2 xl:grid-cols-3';

interface Props extends BestellungsUmfeld {
    eintraege: BestellungAmOrt[];
    /** Name der Liste für Screenreader. */
    name: string;
    /** In der Suche: bei jeder Bestellung steht, in welchem Reiter sie liegt. */
    mitFundort?: boolean;
}

/** Bestellungen als Karten oder als Liste, je nachdem, was oben gewählt ist. */
export function BestellungsAnsicht({ eintraege, name, mitFundort = false, heute, aktionen, beschaeftigt, ansicht, offen, onAufklappen }: Props) {
    const mitLieferung = mitFundort || eintraege.some(e => e.ort === 'bestellt');
    const angaben = ({ kette, ort }: BestellungAmOrt): EineBestellung => ({
        kette, ort, heute, aktionen, mitLieferung, beschaeftigt: beschaeftigt.has(kette.id), offen: offen.has(kette.id),
        onAufklappen: () => onAufklappen(kette.id), fundort: mitFundort ? TAB_NAME[ort] : undefined,
    });
    if (ansicht === 'karten') return <div className={RASTER}>{eintraege.map(e => <BestellungsKarte key={e.kette.id} {...angaben(e)} />)}</div>;

    const spalten = [
        { titel: 'Lieferant', stil: 'w-[21%] pl-6 text-left' },
        ...(mitLieferung ? [{ titel: 'Lieferung', stil: 'w-[20%] text-left' }] : []),
        { titel: 'Belege', stil: 'text-left' },
        { titel: 'Betrag', stil: 'w-[17%] text-right' },
        { titel: eintraege.every(e => e.ort === 'vergangene') ? 'Abschluss' : 'Nächster Schritt', stil: 'w-[19%] pr-6 text-right' },
    ];
    return (
        <Card className="overflow-x-auto rounded-xl">
            <table aria-label={name} className="w-full min-w-[62rem] table-fixed">
                <thead>
                    <tr>{spalten.map(s => <th key={s.titel} scope="col" className={`px-3 py-3.5 text-[13px] font-medium text-slate-500 ${s.stil}`}>{s.titel}</th>)}</tr>
                </thead>
                {eintraege.map(e => <BestellungsZeile key={e.kette.id} {...angaben(e)} spalten={spalten.length} />)}
            </table>
        </Card>
    );
}

/** Platzhalter in der gewählten Ansicht, solange die erste Antwort fehlt. */
export function BestellungenLaden({ ansicht }: { ansicht: Ansicht }) {
    const karten = ansicht === 'karten';
    return (
        <div className={karten ? RASTER : 'overflow-hidden rounded-xl border border-slate-200 bg-white'} role="status" aria-label="Bestellungen werden geladen">
            {[0, 1, 2].map(i => (karten ? (
                <Card key={i} className="h-60 space-y-5 rounded-xl p-6 motion-safe:animate-pulse">
                    <div className="h-5 w-1/2 rounded bg-slate-200" />
                    <div className="h-10 w-2/3 rounded bg-slate-100" />
                    <div className="h-1 w-full rounded bg-slate-100" />
                    <div className="h-9 w-full rounded bg-slate-100" />
                </Card>
            ) : (
                <div key={i} className="flex h-24 items-center gap-10 border-t border-slate-100 px-6 first:border-t-0 motion-safe:animate-pulse">
                    <div className="h-5 w-1/4 rounded bg-slate-200" />
                    <div className="h-5 flex-1 rounded bg-slate-100" />
                    <div className="h-9 w-40 rounded bg-slate-100" />
                </div>
            )))}
        </div>
    );
}
