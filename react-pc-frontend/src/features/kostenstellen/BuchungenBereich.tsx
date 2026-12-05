import { useEffect } from 'react';
import { Card } from '../../components/ui/card';
import { MehrLadenLeiste } from '../../components/ui/mehr-laden-leiste';
import { useToast } from '../../components/ui/toast';
import { BuchungenFilterLeiste } from './BuchungenFilterLeiste';
import { BuchungenListe } from './BuchungenListe';
import { buchungenZaehlerText } from './buchungFormat';
import { StreckungInfo } from './kostenstellenInfos';
import { useKostenstelleBuchungen } from './useKostenstelleBuchungen';
import { BUCHUNGEN_FILTER_LEER, hatBuchungenFilter, type DetailFilter } from './adresse';

interface Props {
    kostenstelleId: number;
    filter: DetailFilter;
    onFilter: (teil: Partial<DetailFilter>, optionen?: { ersetzen?: boolean }) => void;
    /** Meldet die Trefferzahl des Filters nach oben (der Download im Seitenkopf braucht sie). */
    onGesamt?: (gesamt: number) => void;
}

/** Karte „Buchungen“ der Detailseite: Kopf mit Zähler, Filterleiste, Liste und „Mehr laden“. */
export function BuchungenBereich({ kostenstelleId, filter, onFilter, onGesamt }: Props) {
    const toast = useToast();
    const liste = useKostenstelleBuchungen(kostenstelleId, filter, toast.error);
    const ersteSeiteLaedt = liste.laedt && liste.eintraege.length === 0;
    const { gesamt } = liste;
    useEffect(() => { onGesamt?.(gesamt); }, [gesamt, onGesamt]);

    return (
        <Card>
            <div className="space-y-3 border-b border-slate-100 p-4">
                <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1">
                    <div className="flex items-center gap-1">
                        <h2 className="font-semibold text-slate-900">Buchungen</h2>
                        <StreckungInfo />
                    </div>
                    <p className="text-sm tabular-nums text-slate-700" aria-live="polite">
                        {!ersteSeiteLaedt && !liste.fehler && buchungenZaehlerText(liste.gesamt, liste.summe)}
                    </p>
                </div>
                <BuchungenFilterLeiste filter={filter} lieferantName={liste.lieferantName} onFilter={onFilter} />
            </div>
            <BuchungenListe
                eintraege={liste.eintraege}
                laedt={liste.laedt}
                fehler={liste.fehler}
                filter={filter}
                hatFilter={hatBuchungenFilter(filter)}
                onErneut={liste.neuLaden}
                onFilterZuruecksetzen={() => onFilter(BUCHUNGEN_FILTER_LEER)}
            />
            {liste.eintraege.length > 0 && (
                <MehrLadenLeiste
                    className="border-t border-slate-100 p-4"
                    angezeigt={liste.eintraege.length}
                    gesamt={liste.gesamt}
                    laedtMehr={liste.laedtMehr}
                    onMehrLaden={liste.mehrLaden}
                />
            )}
        </Card>
    );
}
