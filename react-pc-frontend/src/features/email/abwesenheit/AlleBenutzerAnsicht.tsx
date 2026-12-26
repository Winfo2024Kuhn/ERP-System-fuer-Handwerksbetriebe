import { useState } from 'react';
import { CalendarClock, MailCheck, TriangleAlert } from 'lucide-react';
import { Card } from '../../../components/ui/card';
import { VerbindungsHinweis } from '../../../components/ui/lade-anzeige';
import { ListenGeruest, OeffnenZeile } from '../../../components/ui/listen-zeile';
import { MehrLadenLeiste } from '../../../components/ui/mehr-laden-leiste';
import { StatusChip } from '../../../components/ui/status-chip';
import { SuchFeld } from '../../../components/ui/such-feld';
import { useToast } from '../../../components/ui/toast';
import { useNachladeListe } from '../../../hooks/useNachladeListe';
import { formatIsoDatumDe } from '../../../lib/urlaubstage';
import { ladeBenutzer, type BenutzerZeile } from './abwesenheitApi';
import { PersonAbwesenheitAnsicht } from './PersonAbwesenheitAnsicht';

/** Nur Admins: wer gerade automatisch antwortet. Ein Klick öffnet dieselbe Ansicht wie „Meine Abwesenheit“. */
export function AlleBenutzerAnsicht() {
    const toast = useToast();
    const [suche, setSuche] = useState('');
    const [offen, setOffen] = useState<number | null>(null);
    const liste = useNachladeListe<BenutzerZeile>(`benutzer-${suche}`, (seite, signal) => ladeBenutzer(suche, seite, signal), toast.error, (b) => b.profilId);

    if (offen !== null) return <PersonAbwesenheitAnsicht ziel={offen} onZurueck={() => setOffen(null)} onGespeichert={liste.neuLaden} />;
    const leer = liste.eintraege.length === 0;
    return (
        <div className="space-y-4">
            <div className="flex min-h-10 flex-wrap items-center justify-between gap-3">
                <h3 className="text-lg font-semibold text-slate-900">Alle Benutzer</h3>
                <SuchFeld wert={suche} onSuche={setSuche} beschriftung="Benutzer suchen" platzhalter="Name suchen" maxLaenge={100} className="w-full sm:w-72" />
            </div>
            {leer && liste.fehler ? <Card className="flex justify-center py-10"><VerbindungsHinweis text={liste.fehler} onErneut={liste.neuLaden} /></Card>
                : leer && liste.laedt ? <ListenGeruest text="Benutzer werden geladen" />
                    : leer ? <Card className="py-10 text-center text-sm text-slate-700">{suche ? `Kein Benutzer passt zu „${suche}“.` : 'Noch keine aktiven Benutzer.'}</Card>
                        : (
                            <>
                                <Card>
                                    <ul className="divide-y divide-slate-200">
                                        {liste.eintraege.map((b) => (
                                            <OeffnenZeile key={b.profilId} titel={b.name} zweck="Abwesenheit öffnen" unterzeile={b.emailAdresse} onOeffnen={() => setOffen(b.profilId)}><Stand zeile={b} /></OeffnenZeile>
                                        ))}
                                    </ul>
                                </Card>
                                <MehrLadenLeiste angezeigt={liste.eintraege.length} gesamt={liste.gesamt} laedtMehr={liste.laedtMehr} onMehrLaden={liste.mehrLaden} />
                            </>
                        )}
        </div>
    );
}

function Stand({ zeile: { postfachHinweis, naechste } }: { zeile: BenutzerZeile }) {
    if (postfachHinweis === 'KEIN_POSTFACH') return <StatusChip art="achtung" symbol={TriangleAlert}>Kein Postfach</StatusChip>;
    if (postfachHinweis === 'ANTWORTET_NICHT') return <StatusChip art="achtung" symbol={TriangleAlert}>Postfach antwortet nicht</StatusChip>;
    if (naechste?.status === 'AKTIV') return <StatusChip art="gut" symbol={MailCheck}>{`Antwortet gerade, bis ${formatIsoDatumDe(naechste.bis)}`}</StatusChip>;
    if (naechste) return <StatusChip art="neutral" symbol={CalendarClock}>{`Geplant ab ${formatIsoDatumDe(naechste.von)}`}</StatusChip>;
    return <span className="text-sm text-slate-600">Nichts eingestellt</span>;
}
