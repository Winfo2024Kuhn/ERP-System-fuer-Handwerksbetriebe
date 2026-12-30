import { useState } from 'react';
import { History } from 'lucide-react';
import { MehrLadenLeiste } from '../../../../components/ui/mehr-laden-leiste';
import { useToast } from '../../../../components/ui/toast';
import { fehlerText } from '../../../../lib/apiFehler';
import { formatDatumUhrzeit } from '../../../../lib/datum';
import { VERLAUF_SYMBOLE } from '../stand';
import { VERLAUF_SEITE, wareneingangApi } from '../wareneingangApi';
import type { Nachweis, VerlaufEintrag } from '../wareneingangTypen';

const schluessel = (e: VerlaufEintrag) => `${e.art}-${e.id}`;

function Eintrag({ eintrag: { art, text, von, am } }: { eintrag: VerlaufEintrag }) {
    const Symbol = VERLAUF_SYMBOLE[art] ?? History;
    return (
        <li className="flex items-start gap-3">
            <Symbol aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" />
            <div className="min-w-0 [overflow-wrap:anywhere]">
                <p className="text-slate-900">{text}</p>
                <p className="text-slate-500">{von} · {formatDatumUhrzeit(am)}</p>
            </div>
        </li>
    );
}

/** Verlauf einer Lieferung, neueste zuerst. Die erste Seite bringt der Nachweis mit, ältere kommen auf Klick. */
export function VerlaufListe({ nachweis }: { nachweis: Nachweis }) {
    const toast = useToast();
    const [mehr, setMehr] = useState<{ eintraege: VerlaufEintrag[]; seite: number; ende: boolean }>({ eintraege: [], seite: 0, ende: false });
    const [gesamt, setGesamt] = useState(nachweis.verlaufGesamt);
    const [laedt, setLaedt] = useState(false);
    // Kam inzwischen ein Eintrag dazu, rutscht der letzte auf die nächste Seite und käme doppelt. Die Gesamtzahl
    // wird dann nie erreicht, deshalb ist auch nach einer nicht vollen Seite Schluss
    const eintraege = [...new Map([...nachweis.verlauf, ...mehr.eintraege].map(e => [schluessel(e), e])).values()];

    const mehrLaden = async () => {
        setLaedt(true);
        try {
            const seite = await wareneingangApi.verlauf(nachweis.lieferung.id, mehr.seite + 1);
            setMehr({ eintraege: [...mehr.eintraege, ...seite.eintraege], seite: mehr.seite + 1, ende: seite.eintraege.length < VERLAUF_SEITE });
            setGesamt(seite.gesamt);
        } catch (err) {
            toast.error(fehlerText(err, 'Der ältere Verlauf konnte nicht geladen werden.'));
        } finally {
            setLaedt(false);
        }
    };

    return (
        <div className="space-y-4">
            <ol className="space-y-3 text-sm">
                {eintraege.map(e => <Eintrag key={schluessel(e)} eintrag={e} />)}
            </ol>
            {!mehr.ende && eintraege.length < gesamt && <MehrLadenLeiste angezeigt={eintraege.length} gesamt={gesamt} laedtMehr={laedt} onMehrLaden={() => void mehrLaden()} />}
        </div>
    );
}
