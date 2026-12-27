import { CalendarCheck, History, LockKeyhole } from 'lucide-react';
import { Button, LinkKnopf } from '../../components/ui/button';
import { monatsName } from '../../lib/datum';
import type { Monatsabschluss } from './kalenderTypen';

interface Props {
    mitarbeiterId: number;
    jahr: number;
    monat: number;
    /** Stand des gewählten Monats; `null`, solange er lädt oder nicht geladen werden konnte. */
    abschluss: Monatsabschluss | null;
    laedt: boolean;
    fehler: string | null;
    onNeuLaden: () => void;
    /** Knopf zur Seite „Monatsabschluss“ und Verlauf sehen nur Admins; ob der Monat offen ist, sieht jeder. */
    istAdmin: boolean;
}

/** Kasten „Monatsabschluss“ im Zeitkalender: Ist der Monat noch offen oder schon abgeschlossen? */
export function MonatsabschlussKasten({ mitarbeiterId, jahr, monat, abschluss, laedt, fehler, onNeuLaden, istAdmin }: Props) {
    const Symbol = abschluss?.festgeschrieben ? LockKeyhole : CalendarCheck;
    return (
        <section aria-label="Monatsabschluss" className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
            <div className="flex flex-wrap items-center justify-between gap-4">
                <div className="min-w-0 flex-1">
                    <h2 className="flex items-center gap-2 font-semibold text-slate-900">
                        <Symbol className={`h-4 w-4 ${abschluss?.festgeschrieben ? 'text-slate-600' : 'text-rose-600'}`} />
                        Monatsabschluss · {monatsName(monat)} {jahr}
                    </h2>
                    {laedt ? <p role="status" className="mt-2 motion-safe:animate-pulse text-sm text-slate-500">Monatsstand wird geladen …</p>
                        : fehler ? <p role="alert" className="mt-1 text-sm text-rose-700">{fehler} Die Zeiten bleiben sichtbar.</p>
                        : abschluss && <p className="mt-1 text-sm text-slate-600">
                            {abschluss.festgeschrieben ? 'Abgeschlossen – die Monatssummen zeigen den festgehaltenen Stand.' : 'Noch offen – die Stunden werden weiterhin aktuell angezeigt.'}
                        </p>}
                </div>
                {fehler ? (
                    <Button size="sm" variant="outline" onClick={onNeuLaden}>Monatsstand erneut laden</Button>
                ) : istAdmin && (
                    <LinkKnopf size="sm" variant="outline" to={`/monatsabschluss?jahr=${jahr}&monat=${monat}&mitarbeiterId=${mitarbeiterId}`}>
                        Zum Monatsabschluss
                    </LinkKnopf>
                )}
            </div>
            {istAdmin && !!abschluss?.audit.length && <Verlauf eintraege={abschluss.audit} />}
        </section>
    );
}

function Verlauf({ eintraege }: { eintraege: Monatsabschluss['audit'] }) {
    return (
        <details className="mt-3 border-t border-slate-100 pt-3 text-sm">
            <summary className="w-fit cursor-pointer rounded text-slate-700 hover:text-rose-700 focus-visible:ring-2 focus-visible:ring-rose-500">
                <History className="mr-2 inline h-4 w-4" />Verlauf der Monatsabschlüsse ({eintraege.length})
            </summary>
            <ol className="mt-3 space-y-2 text-slate-600">
                {eintraege.map(e => (
                    <li key={e.id}>
                        <span className="font-medium text-slate-800">{e.aktion === 'ABSCHLIESSEN' ? 'Abgeschlossen' : 'Wieder geöffnet'}</span> von {e.akteurName} · {new Date(e.zeitpunkt).toLocaleString('de-DE')}
                    </li>
                ))}
            </ol>
        </details>
    );
}
