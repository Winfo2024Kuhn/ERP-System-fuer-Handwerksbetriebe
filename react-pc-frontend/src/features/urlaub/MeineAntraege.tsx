import { useState } from 'react';
import { Clock, MailPlus, Undo2 } from 'lucide-react';
import { Button, LinkKnopf } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { VerbindungsHinweis } from '../../components/ui/lade-anzeige';
import { ListenGeruest } from '../../components/ui/listen-zeile';
import { MehrLadenLeiste } from '../../components/ui/mehr-laden-leiste';
import { SegmentAuswahl } from '../../components/ui/segment-auswahl';
import { StatusChip } from '../../components/ui/status-chip';
import { useToast } from '../../components/ui/toast';
import type { NachladeListe } from '../../hooks/useNachladeListe';
import { fehlerText } from '../../lib/apiFehler';
import { AntragStatusChip } from './AntragStatusChip';
import { zieheZurueck, type AntragStatus, type MeinAntrag } from './meinUrlaubApi';
import { abwesenheitLink, rueckzugFrage, statusText, typText, zeitraumText, zurueckziehenFrage } from './urlaubsTexte';

export type AntragFilter = AntragStatus | 'ALLE';

const LEER: Record<AntragFilter, string> = {
    ALLE: 'Du hast noch keinen Antrag gestellt.',
    OFFEN: 'Du hast keinen offenen Antrag.',
    GENEHMIGT: 'Kein Antrag ist genehmigt.',
    ABGELEHNT: 'Kein Antrag wurde abgelehnt.',
    STORNIERT: 'Kein Antrag ist storniert.',
};
const FILTER = (Object.keys(LEER) as AntragFilter[]).map((wert) => ({ wert, text: wert === 'ALLE' ? 'Alle' : statusText(wert) }));

interface MeineAntraegeProps {
    liste: NachladeListe<MeinAntrag>;
    filter: AntragFilter;
    onFilter: (filter: AntragFilter) => void;
    /** Nach dem Zurückziehen: Resturlaub und Glocke stimmen sonst nicht mehr. */
    onZurueckgezogen: (antrag: MeinAntrag) => void;
}

/** Alle eigenen Anträge, auch vergangene und die aus der Handy-App. Der Server filtert. */
export function MeineAntraege({ liste, filter, onFilter, onZurueckgezogen }: MeineAntraegeProps) {
    const leer = liste.eintraege.length === 0;
    return (
        <section aria-labelledby="meine-antraege" className="space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-3">
                <h2 id="meine-antraege" className="text-lg font-semibold text-slate-900">Meine Anträge</h2>
                <SegmentAuswahl beschriftung="Stand" optionen={FILTER} wert={filter} onChange={(wert) => onFilter(wert as AntragFilter)} />
            </div>
            {leer && liste.fehler ? <Card className="flex justify-center py-10"><VerbindungsHinweis text={liste.fehler} onErneut={liste.neuLaden} /></Card>
                : leer && liste.laedt ? <ListenGeruest text="Deine Anträge werden geladen" />
                    : leer ? <Card className="px-6 py-8 text-sm text-slate-700">{LEER[filter]}</Card>
                        : (
                            <>
                                <Card><ul className="divide-y divide-slate-200">{liste.eintraege.map((a) => <Zeile key={a.id} antrag={a} onZurueckgezogen={onZurueckgezogen} onVeraltet={liste.neuLaden} />)}</ul></Card>
                                <MehrLadenLeiste angezeigt={liste.eintraege.length} gesamt={liste.gesamt} laedtMehr={liste.laedtMehr} onMehrLaden={liste.mehrLaden} />
                            </>
                        )}
        </section>
    );
}

function Zeile({ antrag, onZurueckgezogen, onVeraltet }: { antrag: MeinAntrag; onZurueckgezogen: (antrag: MeinAntrag) => void; onVeraltet: () => void }) {
    const confirm = useConfirm();
    const toast = useToast();
    const [laeuft, setLaeuft] = useState(false);
    const zeitraum = zeitraumText(antrag);
    const mitAdmin = antrag.rueckzug === 'MIT_GENEHMIGUNG';
    const aktion = mitAdmin ? 'Zurückziehen beantragen' : 'Zurückziehen';

    const zurueckziehen = async () => {
        const weiter = await confirm({
            title: mitAdmin ? 'Zurückziehen beantragen?' : 'Antrag zurückziehen?', message: mitAdmin ? rueckzugFrage(antrag) : zurueckziehenFrage(antrag),
            confirmLabel: aktion, cancelLabel: 'Abbrechen', variant: 'warning', standardFokus: 'abbrechen',
        });
        if (!weiter) return;
        setLaeuft(true);
        try {
            const neu = await zieheZurueck(antrag.id);
            onZurueckgezogen(neu);
            toast.success(neu.status === 'STORNIERT' ? 'Antrag zurückgezogen.' : 'Zurückziehen beantragt. Ein Admin entscheidet darüber.');
        } catch (err) {
            // Meist hat inzwischen jemand entschieden: den aktuellen Stand zeigen.
            onVeraltet();
            toast.error(fehlerText(err, 'Der Antrag konnte nicht zurückgezogen werden.'));
        } finally {
            setLaeuft(false);
        }
    };

    return (
        <li className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-x-4 gap-y-2 px-5 py-3 md:grid-cols-[15rem_12rem_minmax(0,1fr)_auto]">
            <div>
                <p className="font-medium tabular-nums text-slate-900">{zeitraum}</p>
                <p className="text-sm text-slate-600">{typText(antrag.typ)}</p>
            </div>
            <div className="flex flex-col items-start gap-1">
                <AntragStatusChip status={antrag.status} />
                {antrag.rueckzug === 'BEANTRAGT' && <StatusChip art="achtung" symbol={Clock}>Zurückziehen beantragt</StatusChip>}
            </div>
            <p className="min-w-0 text-sm text-slate-700 [overflow-wrap:anywhere]">{antrag.bemerkung}</p>
            <div className="flex min-h-9 items-center justify-end gap-2">
                {antrag.abwesenheitVorschlagen && <LinkKnopf to={abwesenheitLink(antrag)} variant="outline" size="sm"><MailPlus aria-hidden="true" className="h-4 w-4" /> Abwesenheit einstellen</LinkKnopf>}
                {(antrag.rueckzug === 'SOFORT' || mitAdmin) && <Button type="button" variant="ghost" size="sm" disabled={laeuft} aria-label={`${aktion}: ${typText(antrag.typ)} ${zeitraum}`} onClick={() => void zurueckziehen()}><Undo2 aria-hidden="true" className="h-4 w-4" /> {aktion}</Button>}
            </div>
        </li>
    );
}
