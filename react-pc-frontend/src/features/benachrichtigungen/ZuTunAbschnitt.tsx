import { useMemo, useState } from 'react';
import { ChevronDown } from 'lucide-react';
import { cn } from '../../lib/utils';
import { Abschnitt } from './Abschnitt';
import { ZuTunInfo } from './infos';
import type { NotificationSummary, RecentItemDto } from './meldungen';
import { GANZE_ZEILE, MeldungsZeile } from './MeldungsZeile';
import { RestZeile } from './RestZeile';
import { aufgabenListe } from './zusammenfassen';

/** Aufgaben: bleiben stehen, bis sie getan sind oder weggeklickt werden. Die Reihenfolge legt der Server fest. */
export function ZuTunAbschnitt({ summary, onWegklicken }: { summary: NotificationSummary; onWegklicken: (item: RecentItemDto) => void }) {
    const [aufgeklappt, setAufgeklappt] = useState<ReadonlySet<string>>(new Set());
    const { zeilen, reste } = useMemo(() => aufgabenListe(summary, aufgeklappt), [summary, aufgeklappt]);

    const umschalten = (schluessel: string) => setAufgeklappt(vorher => {
        const neu = new Set(vorher);
        if (!neu.delete(schluessel)) neu.add(schluessel);
        return neu;
    });

    return (
        <Abschnitt
            titel="Zu tun"
            // Ohne die Knöpfe „n weitere anzeigen“, sonst passt die Zahl nicht zu Glocke und Seitenkopf.
            anzahl={Math.max(summary.zuTunCount, zeilen.filter(z => z.art === 'eintrag').length)}
            auffaellig
            info={<ZuTunInfo />}
            rechts={zeilen.length > 1 && <p className="text-sm text-slate-500">Dringendes zuerst</p>}
            leerText="Nichts zu tun."
        >
            {zeilen.map(zeile => (zeile.art === 'eintrag' ? (
                <MeldungsZeile key={zeile.item.id} item={zeile.item} onWegklicken={onWegklicken} />
            ) : (
                <li key={`mehr-${zeile.schluessel}`} className="relative py-2.5 pl-16 pr-5 text-sm transition-colors hover:bg-slate-50">
                    <button
                        type="button"
                        aria-expanded={zeile.offen}
                        onClick={() => umschalten(zeile.schluessel)}
                        className={cn('inline-flex items-center gap-1.5 text-rose-700', GANZE_ZEILE)}
                    >
                        {zeile.offen ? 'Weniger anzeigen' : `${zeile.anzahl} weitere anzeigen`}
                        {zeile.name && <span className="text-slate-500"> · {zeile.name}</span>}
                        <ChevronDown aria-hidden="true" className={cn('h-4 w-4', zeile.offen && 'rotate-180')} />
                    </button>
                </li>
            )))}
            {reste.map(rest => <RestZeile key={rest.kategorie.type} rest={rest} />)}
        </Abschnitt>
    );
}
