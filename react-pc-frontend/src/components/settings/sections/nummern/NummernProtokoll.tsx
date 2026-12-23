import { useId } from 'react';
import { History } from 'lucide-react';
import { Button } from '../../../ui/button';
import { Card } from '../../../ui/card';
import { MehrLadenLeiste } from '../../../ui/mehr-laden-leiste';
import { formatDatumUhrzeit } from '../../../../lib/datum';
import type { NachladeListe } from '../../../../hooks/useNachladeListe';
import { BEREICH_NAMEN, type NummernProtokollEintrag } from './nummernTypen';

/** Wer wann welche Regel geändert hat. Nur zum Lesen: Das Protokoll gehört zur Steuerprüfung. */
export function NummernProtokoll({ liste }: { liste: NachladeListe<NummernProtokollEintrag> }) {
    const titelId = useId();
    const { eintraege, gesamt, laedt, laedtMehr, fehler, mehrLaden, neuLaden } = liste;
    return (
        <Card className="p-6">
            <section aria-labelledby={titelId}>
                <h3 id={titelId} className="mb-3 flex items-center gap-2 text-lg font-semibold text-slate-900">
                    <History className="h-5 w-5 text-rose-600" aria-hidden="true" />
                    Letzte Änderungen
                </h3>
                {fehler && eintraege.length === 0 ? (
                    <div className="space-y-2 text-sm text-slate-700">
                        <p>{fehler}</p>
                        <Button variant="outline" size="sm" onClick={neuLaden}>Änderungen erneut laden</Button>
                    </div>
                ) : laedt && eintraege.length === 0 ? (
                    <p className="text-sm text-slate-500">Lade Änderungen …</p>
                ) : eintraege.length === 0 ? (
                    <p className="text-sm text-slate-500">Noch keine Änderungen. Bisher gelten die Nummern wie ausgeliefert.</p>
                ) : (
                    <>
                        <ul className="divide-y divide-slate-100">
                            {eintraege.map((e) => (
                                <li key={e.id} className="py-2.5 text-sm">
                                    <p className="text-xs text-slate-500">
                                        {formatDatumUhrzeit(e.zeitpunkt)} · {BEREICH_NAMEN[e.bereich] ?? e.bereich} · {e.benutzer ?? 'Unbekannt'}
                                    </p>
                                    <p className="mt-0.5 text-slate-700 [overflow-wrap:anywhere]">{e.beschreibung}</p>
                                </li>
                            ))}
                        </ul>
                        <MehrLadenLeiste angezeigt={eintraege.length} gesamt={gesamt} laedtMehr={laedtMehr} onMehrLaden={mehrLaden} className="mt-3" />
                    </>
                )}
            </section>
        </Card>
    );
}
