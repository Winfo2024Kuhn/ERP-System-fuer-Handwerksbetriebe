import { useEffect, useId } from 'react';
import { Link } from 'react-router-dom';
import { CircleAlert, RefreshCw } from 'lucide-react';
import { Button } from '../../../ui/button';
import { HintergrundInfo } from '../../../ui/info-button';
import { useToast } from '../../../ui/toast';
import { istLeer, useSpamAuswertung, type SpamAuswertungDaten } from '../../../../features/email/spamAuswertung';
import { emailCenterPfad, VIELLEICHT_SPAM } from '../../../../features/email/spamVerdacht';

const TITEL = 'Erkennung in den letzten 30 Tagen';
const zahl = (wert: number) => wert.toLocaleString('de-DE');

function Zeilen({ daten }: { daten: SpamAuswertungDaten }) {
    const zeilen: { text: string; wert: number }[] = [
        { text: 'Von Hand als „Ist Spam“ markiert', wert: daten.istSpamVonHand },
        { text: 'Von Hand als „Kein Spam“ markiert', wert: daten.keinSpamVonHand },
        { text: 'Automatisch aussortiert', wert: daten.automatischSpam },
        { text: 'Von der KI geprüft', wert: daten.kiPruefungen },
    ];
    const zeile = 'flex items-baseline justify-between gap-4 py-1.5';
    return (
        <ul aria-label={TITEL} className="divide-y divide-slate-100 text-sm">
            {zeilen.map(({ text, wert }) => (
                <li key={text} className={zeile}>
                    <span className="text-slate-700">{text}</span>
                    <span className="font-medium tabular-nums text-slate-900">{zahl(wert)}</span>
                </li>
            ))}
            <li className={zeile}>
                <span className="text-slate-700">Offen als „{VIELLEICHT_SPAM}“</span>
                <span className="flex items-baseline gap-2">
                    <span className="font-medium tabular-nums text-slate-900">{zahl(daten.vielleichtSpamOffen)}</span>
                    {daten.vielleichtSpamOffen > 0 && (
                        <Link to={emailCenterPfad('inbox', null, true)}
                            aria-label={`${zahl(daten.vielleichtSpamOffen)} offene E-Mails mit „${VIELLEICHT_SPAM}“ ansehen`}
                            className="rounded text-rose-700 underline-offset-2 hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                            ansehen
                        </Link>
                    )}
                </span>
            </li>
        </ul>
    );
}

/**
 * Kleiner Block unter „Unklare E-Mails auf Spam prüfen“: wie oft jemand in den letzten 30 Tagen korrigiert hat, was
 * automatisch aussortiert und was die KI geprüft hat. Laden, leer und Fehler sehen verschieden aus; ohne Admin-Recht
 * (403) erscheint der Block gar nicht.
 */
export function SpamAuswertung() {
    const titelId = useId();
    const toast = useToast();
    const { zustand, neuLaden } = useSpamAuswertung(30);
    const fehlerMeldung = zustand.art === 'fehler' ? zustand.meldung : null;
    useEffect(() => { if (fehlerMeldung) toast.error(fehlerMeldung); }, [fehlerMeldung, toast]);

    if (zustand.art === 'keinRecht') return null;
    return (
        <section aria-labelledby={titelId} data-testid="spam-auswertung" className="sm:col-span-2 rounded-lg bg-slate-50 px-3 py-2">
            <div className="flex items-center gap-1">
                <h4 id={titelId} className="text-sm font-semibold text-slate-800">{TITEL}</h4>
                <HintergrundInfo titel={TITEL}
                    hintergrund="Das Programm zählt, wie oft in den letzten 30 Tagen jemand im Betrieb von Hand „Ist Spam“ oder „Kein Spam“ geklickt hat."
                    wirkung="Je kleiner diese Zahlen, desto besser trifft die Erkennung. Viele Klicks auf „Ist Spam“ heißen: Es rutscht zu viel durch." />
            </div>
            {zustand.art === 'laedt' && (
                <div data-testid="spam-auswertung-laedt" aria-busy className="mt-1 space-y-2 py-1">
                    {[0, 1, 2].map(i => <div key={i} className="h-4 rounded bg-slate-200 motion-safe:animate-pulse" />)}
                </div>
            )}
            {zustand.art === 'fehler' && (
                <div role="alert" className="mt-1 flex flex-wrap items-center gap-2 text-sm text-red-800">
                    <CircleAlert aria-hidden="true" className="h-4 w-4 shrink-0 text-red-600" />
                    <span className="min-w-0 flex-1">{zustand.meldung}</span>
                    <Button type="button" variant="outline" size="sm" onClick={neuLaden}>
                        <RefreshCw aria-hidden="true" className="h-4 w-4" />Erneut laden
                    </Button>
                </div>
            )}
            {zustand.art === 'fertig' && (istLeer(zustand.daten)
                ? <p className="mt-1 text-sm text-slate-600">In den letzten 30 Tagen gab es noch nichts zu zählen.</p>
                : <Zeilen daten={zustand.daten} />)}
        </section>
    );
}
