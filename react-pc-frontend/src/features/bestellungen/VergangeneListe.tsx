import { MehrLadenLeiste } from '../../components/ui/mehr-laden-leiste';
import type { NachladeListe } from '../../hooks/useNachladeListe';
import { VergangeneInfo } from './bestellungenInfos';
import { KartenFehler, KartenLaden, KartenLeer, KartenRaster, type KartenUmfeld } from './KartenRaster';
import type { DokumentenKette } from './ketteTypen';
import { VergangeneFilterLeiste } from './VergangeneFilterLeiste';
import { istGefiltert, type VergangeneFilter } from './vergangeneLaden';

/** Karten vergangener Bestellungen mit „Mehr laden“. Den leeren Fall zeigt der Aufrufer. */
export function VergangeneKarten({ liste, umfeld }: { liste: NachladeListe<DokumentenKette>; umfeld: KartenUmfeld }) {
    return (
        <div className="space-y-4">
            <KartenRaster {...umfeld} karten={liste.eintraege.map(kette => ({ kette, ort: 'vergangene' }))} />
            <MehrLadenLeiste angezeigt={liste.eintraege.length} gesamt={liste.gesamt} laedtMehr={liste.laedtMehr} onMehrLaden={liste.mehrLaden} />
        </div>
    );
}

interface Props {
    liste: NachladeListe<DokumentenKette>;
    filter: VergangeneFilter;
    onFilter: (filter: VergangeneFilter) => void;
    umfeld: KartenUmfeld;
}

/** Inhalt von „Vergangene“: was zugeordnet oder abgelegt ist, mit Filtern. */
export function VergangeneListe({ liste, filter, onFilter, umfeld }: Props) {
    return (
        <div className="space-y-5">
            <div className="flex items-center gap-1">
                <h2 className="text-base font-semibold text-slate-900">Vergangene Bestellungen</h2>
                <VergangeneInfo />
            </div>
            <VergangeneFilterLeiste filter={filter} onFilter={onFilter} />
            {liste.eintraege.length > 0 ? <VergangeneKarten liste={liste} umfeld={umfeld} />
                : liste.laedt ? <KartenLaden />
                    : liste.fehler ? <KartenFehler text={liste.fehler} onNeuLaden={liste.neuLaden} />
                        : istGefiltert(filter)
                            ? <KartenLeer titel="Mit diesen Filtern gibt es keine vergangene Bestellung." text="Nimm einen Filter weg oder setz alle zurück." />
                            : <KartenLeer titel="Noch nichts Vergangenes." text="Zugeordnete und abgelegte Bestellungen stehen später hier." />}
        </div>
    );
}
