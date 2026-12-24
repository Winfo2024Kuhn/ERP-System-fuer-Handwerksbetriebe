import type { ReactNode } from 'react';
import { CheckCircle2, XCircle } from 'lucide-react';
import { formatWann } from '../../../../features/telefon/format';
import type { TelefonEinstellungen } from '../../../../features/telefon/types';

/** Läuft die Anbindung gerade? Letzter Abruf, Anrufmonitor, letzter Fehler. */
export function FritzboxStand({ stand }: { stand: TelefonEinstellungen }) {
    return (
        <dl aria-label="Stand der Telefon-Anbindung" className="flex flex-wrap justify-between gap-x-5 gap-y-2 rounded-lg border border-slate-200 bg-slate-50 px-4 py-2 text-sm">
            <Angabe name="Zuletzt abgerufen">
                <span className="font-medium text-slate-900">{stand.letzteAbholung ? formatWann(stand.letzteAbholung) : 'noch nie'}</span>
            </Angabe>
            <Angabe name="Anrufmonitor (für das Anruf-Fenster)">
                <span className="flex items-center gap-1.5 font-medium">
                    {stand.anrufmonitorVerbunden
                        ? <><CheckCircle2 aria-hidden="true" className="h-4 w-4 text-emerald-600" /><span className="text-emerald-700">verbunden</span></>
                        : <><XCircle aria-hidden="true" className="h-4 w-4 text-slate-500" /><span className="text-slate-600">nicht verbunden</span></>}
                </span>
            </Angabe>
            <Angabe name="Letzter Fehler">
                <span className={stand.letzterFehler ? 'font-medium text-rose-700 [overflow-wrap:anywhere]' : 'text-slate-600'}>{stand.letzterFehler || 'keiner'}</span>
            </Angabe>
        </dl>
    );
}

function Angabe({ name, children }: { name: string; children: ReactNode }) {
    return <div className="min-w-0"><dt className="text-xs text-slate-500">{name}</dt><dd>{children}</dd></div>;
}
