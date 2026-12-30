import { MehrLadenLeiste } from '../../components/ui/mehr-laden-leiste';
import type { NachladeListe } from '../../hooks/useNachladeListe';
import { VergangeneInfo } from './bestellungenInfos';
import { AnsichtSchalter } from './AnsichtSchalter';
import { BestellungenLaden, BestellungsAnsicht } from './BestellungsAnsicht';
import { ListeLeer, ListenFehler } from './ListenHinweise';
import type { BestellungsUmfeld } from './umfeld';
import type { DokumentenKette } from './ketteTypen';
import { VergangeneFilterLeiste } from './VergangeneFilterLeiste';
import { istGefiltert, type VergangeneFilter } from './vergangeneLaden';

/** Vergangene Bestellungen mit „Mehr laden“. Den leeren Fall zeigt der Aufrufer. */
export function VergangeneKarten({ liste, umfeld }: { liste: NachladeListe<DokumentenKette>; umfeld: BestellungsUmfeld }) {
    return (
        <div className="space-y-4">
            <BestellungsAnsicht {...umfeld} name="Vergangene Bestellungen" eintraege={liste.eintraege.map(kette => ({ kette, ort: 'vergangene' }))} />
            <MehrLadenLeiste angezeigt={liste.eintraege.length} gesamt={liste.gesamt} laedtMehr={liste.laedtMehr} onMehrLaden={liste.mehrLaden} />
        </div>
    );
}

interface Props {
    liste: NachladeListe<DokumentenKette>;
    filter: VergangeneFilter;
    onFilter: (filter: VergangeneFilter) => void;
    umfeld: BestellungsUmfeld;
}

/** Inhalt von „Vergangene“: was zugeordnet oder abgelegt ist, mit Filtern. */
export function VergangeneListe({ liste, filter, onFilter, umfeld }: Props) {
    return (
        <div className="space-y-5">
            <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex items-center gap-1">
                    <h2 className="text-base font-semibold text-slate-900">Vergangene Bestellungen</h2>
                    <VergangeneInfo />
                </div>
                <AnsichtSchalter umfeld={umfeld} />
            </div>
            <VergangeneFilterLeiste filter={filter} onFilter={onFilter} />
            {liste.eintraege.length > 0 ? <VergangeneKarten liste={liste} umfeld={umfeld} />
                : liste.laedt ? <BestellungenLaden ansicht={umfeld.ansicht} />
                    : liste.fehler ? <ListenFehler text={liste.fehler} onNeuLaden={liste.neuLaden} />
                        : istGefiltert(filter)
                            ? <ListeLeer titel="Mit diesen Filtern gibt es keine vergangene Bestellung." text="Nimm einen Filter weg oder setz alle zurück." />
                            : <ListeLeer titel="Noch nichts Vergangenes." text="Zugeordnete und abgelegte Bestellungen stehen später hier." />}
        </div>
    );
}
