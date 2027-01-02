import { useId } from 'react';
import { BellRing, CalendarClock, CircleStop, Mail, MailWarning, type LucideIcon } from 'lucide-react';
import { aktuellesJahr } from '../../../../lib/datum';
import { Input } from '../../../ui/input';
import { beispielAblauf, TAGE_MELDUNG, tageGueltig, type BeispielSchreiben, type MahnFormular, type TageFeld } from './mahnverfahrenFormular';

interface Schritt {
    feld: TageFeld;
    icon: LucideIcon;
    titel: string;
    /** Steht hinter der Zahl. */
    text: string;
    /** Eindeutiger Name des Felds, beginnt mit dem sichtbaren Text. */
    feldName: string;
    beispiel: string;
}

/** Schreiben, Tage und Beispiel stehen in allen Zeilen untereinander. Mit Luft, weil Schriften je nach Rechner breiter laufen. */
const SPALTEN = 'grid grid-cols-[12rem_17rem_minmax(0,1fr)] gap-x-4';

const beispielText = ({ am, zahlbarBis }: BeispielSchreiben): string =>
    am ? `am ${am}${zahlbarBis ? `, zahlbar bis ${zahlbarBis}` : ''}` : '–';

/** Von der fälligen Rechnung bis zur letzten Mahnung: je Schritt eine Zahl, rechts ein Beispiel, das mitrechnet. */
export function MahnAblauf({ formular, onTage }: { formular: MahnFormular; onTage: (feld: TageFeld, tage: string) => void }) {
    const beispiel = beispielAblauf(formular, aktuellesJahr());
    const frist = (feld: TageFeld, icon: LucideIcon, titel: string, feldName: string, schreiben: BeispielSchreiben): Schritt =>
        ({ feld, icon, titel, text: 'Tage Zeit zum Zahlen', feldName, beispiel: beispielText(schreiben) });
    const schritte: Schritt[] = [
        {
            feld: 'tageBisZahlungserinnerung', icon: CalendarClock, titel: 'Rechnung fällig', text: 'Tage warten',
            feldName: 'Tage warten bis zur Zahlungserinnerung', beispiel: `am ${beispiel.start}`,
        },
        frist('fristZahlungserinnerung', BellRing, 'Zahlungserinnerung', 'Tage Zeit zum Zahlen nach der Zahlungserinnerung', beispiel.zahlungserinnerung),
        frist('fristErsteMahnung', Mail, '1. Mahnung', 'Tage Zeit zum Zahlen nach der 1. Mahnung', beispiel.ersteMahnung),
        frist('fristZweiteMahnung', MailWarning, '2. Mahnung', 'Tage Zeit zum Zahlen nach der 2. Mahnung', beispiel.zweiteMahnung),
    ];
    return (
        <div>
            <div aria-hidden="true" className={`mb-1 pl-12 ${SPALTEN}`}>
                <p className="col-start-3 text-xs font-medium text-slate-600">Beispiel</p>
            </div>
            <ol aria-label="Ablauf der Mahnungen">
                {schritte.map(schritt => (
                    <AblaufSchritt key={schritt.feld} schritt={schritt} tage={formular[schritt.feld]} onTage={tage => onTage(schritt.feld, tage)} />
                ))}
                <li className="flex items-center gap-3">
                    <Kreis icon={CircleStop} blass />
                    <p className="text-sm text-slate-600">Danach mahnt das Programm nicht weiter.</p>
                </li>
            </ol>
        </div>
    );
}

function AblaufSchritt({ schritt, tage, onTage }: { schritt: Schritt; tage: string; onTage: (tage: string) => void }) {
    const id = useId();
    const falsch = !tageGueltig(tage);
    return (
        <li className="flex gap-3">
            <div className="flex flex-col items-center">
                <Kreis icon={schritt.icon} />
                <div className="w-px flex-1 bg-rose-200" />
            </div>
            <div className={`min-h-9 flex-1 pb-3 ${SPALTEN}`}>
                <h4 className="text-sm font-semibold leading-9 text-slate-900">{schritt.titel}</h4>
                <div>
                    <div className="flex items-center gap-2 text-sm text-slate-700">
                        <Input
                            aria-label={schritt.feldName}
                            aria-invalid={falsch || undefined}
                            aria-describedby={falsch ? `${id}-fehler` : undefined}
                            inputMode="numeric"
                            maxLength={5}
                            autoComplete="off"
                            value={tage}
                            onChange={e => onTage(e.target.value)}
                            className="h-9 w-16 text-right tabular-nums disabled:bg-slate-50 disabled:text-slate-500"
                        />
                        <span aria-hidden="true">{schritt.text}</span>
                    </div>
                    {falsch && <p id={`${id}-fehler`} className="mt-1 text-sm text-red-700">{TAGE_MELDUNG}</p>}
                </div>
                <p className="text-sm tabular-nums leading-9 text-slate-600"><span className="sr-only">Beispiel: </span>{schritt.beispiel}</p>
            </div>
        </li>
    );
}

function Kreis({ icon: Icon, blass = false }: { icon: LucideIcon; blass?: boolean }) {
    return (
        <span className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-full border ${blass ? 'border-slate-200 bg-slate-50 text-slate-500' : 'border-rose-200 bg-rose-50 text-rose-600'}`}>
            <Icon aria-hidden="true" className="h-4 w-4" />
        </span>
    );
}
