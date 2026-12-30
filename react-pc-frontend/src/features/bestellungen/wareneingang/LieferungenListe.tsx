import { Card } from '../../../components/ui/card';
import { OeffnenZeile } from '../../../components/ui/listen-zeile';
import { MehrLadenLeiste } from '../../../components/ui/mehr-laden-leiste';
import type { NachladeListe } from '../../../hooks/useNachladeListe';
import { formatDatum } from '../../../lib/datum';
import { lieferscheinName } from './stand';
import { StandSchild } from './StandSchild';
import type { LieferungsZeile } from './wareneingangTypen';

interface Props {
    liste: NachladeListe<LieferungsZeile>;
    onOeffnen: (id: number) => void;
    /** Im Projekt stünde sonst in jeder Zeile dasselbe Projekt. */
    ohneProjekt?: boolean;
}

function angaben(l: LieferungsZeile, ohneProjekt: boolean): string {
    return [
        lieferscheinName(l),
        !ohneProjekt && l.projekte.map(p => p.name).join(', '),
        l.anzahlFotos > 0 && (l.anzahlFotos === 1 ? '1 Foto' : `${l.anzahlFotos} Fotos`),
    ].filter(Boolean).join(' · ');
}

/** Lieferungen untereinander, mit Prüfer und Stand rechts. Ein Klick auf die Zeile öffnet sie. */
export function LieferungenListe({ liste, onOeffnen, ohneProjekt = false }: Props) {
    return (
        <div className="space-y-4">
            <Card>
                <ul aria-label="Lieferungen" className="divide-y divide-slate-100">
                    {liste.eintraege.map(l => (
                        <OeffnenZeile key={l.id} titel={l.lieferantName} zweck={`${lieferscheinName(l)} öffnen`} unterzeile={angaben(l, ohneProjekt)} onOeffnen={() => onOeffnen(l.id)}>
                            {l.kontrolliertVon && <span className="w-60 text-sm text-slate-600 [overflow-wrap:anywhere]">{[l.kontrolliertVon, formatDatum(l.kontrolliertAm)].filter(Boolean).join(', ')}</span>}
                            <span className="w-48"><StandSchild stand={l.stand} /></span>
                        </OeffnenZeile>
                    ))}
                </ul>
            </Card>
            <MehrLadenLeiste angezeigt={liste.eintraege.length} gesamt={liste.gesamt} laedtMehr={liste.laedtMehr} onMehrLaden={liste.mehrLaden} />
        </div>
    );
}
