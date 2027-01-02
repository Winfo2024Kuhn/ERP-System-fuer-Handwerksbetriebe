import { useEffect, useId, useRef, type ReactNode, type RefObject } from 'react';
import { ChevronRight } from 'lucide-react';
import { Link } from 'react-router-dom';
import { cn } from '../../lib/utils';
import { AnzahlMarke } from './Abschnitt';
import { iconFuerEintrag, zahl } from './eintragArten';
import { themaVonEintrag, themaVonKategorie } from './gruppen';
import { BENACHRICHTIGUNGEN_PFAD, hatZiel, type NotificationSummary, type RecentItemDto } from './meldungen';
import { ZeilenIcon } from './MeldungsZeile';
import type { Ladestatus } from './useBenachrichtigungen';
import { Fehlerzustand, Ladezustand, Leerzustand } from './Zustaende';
import { neuigkeitenJeArt } from './zusammenfassen';

const AUFGABEN_IM_FENSTER = 5;
const FOKUSSIERBAR = 'a[href], button, input, select, textarea, [tabindex]:not([tabindex="-1"]), [contenteditable="true"]';
const ZEILE = 'flex items-center gap-3 px-4 py-2 text-sm transition-colors hover:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500';

/** Meldungen ohne eigene Seite (Sicherung, Update) stehen vollständig auf der Seite „Benachrichtigungen“. */
const aufDerSeite = (thema: string) => `${BENACHRICHTIGUNGEN_PFAD}?thema=${encodeURIComponent(thema)}`;

interface GlockenFensterProps {
    id: string;
    data: NotificationSummary | null;
    status: Ladestatus;
    /** Glocke samt Fenster: Klicks darin schließen nicht. */
    rahmen: RefObject<HTMLDivElement | null>;
    /** @param fokusZurueck Fokus auf die Glocke zurückgeben */
    onSchliessen: (fokusZurueck: boolean) => void;
    onNeuLaden: () => void;
}

/**
 * Fenster unter der Glocke: die ersten Aufgaben und je Art von Neuigkeit eine
 * Zeile. Nur zum Hinspringen, abgehakt wird auf der Seite. Hängt bewusst nicht
 * als Portal am `body`, damit Tab von der Glocke ins Fenster und weiter führt.
 */
export function GlockenFenster({ id, data, status, rahmen, onSchliessen, onNeuLaden }: GlockenFensterProps) {
    const fenster = useRef<HTMLDivElement>(null);

    useEffect(() => { fenster.current?.focus(); }, []);

    useEffect(() => {
        const taste = (event: KeyboardEvent) => {
            if (event.key === 'Escape') onSchliessen(true);
        };
        const daneben = (event: MouseEvent) => {
            const ziel = event.target as HTMLElement;
            // Wer daneben etwas Bedienbares anklickt, soll dort landen, sonst zurück zur Glocke.
            if (!rahmen.current?.contains(ziel)) onSchliessen(!ziel.closest(FOKUSSIERBAR));
        };
        // Klicks in eingebettete Seiten (PDF, E-Mail) kommen hier nicht als Mausklick an.
        const inEinbettung = () => {
            if (document.activeElement instanceof HTMLIFrameElement) onSchliessen(false);
        };
        document.addEventListener('keydown', taste);
        document.addEventListener('mousedown', daneben);
        window.addEventListener('blur', inEinbettung);
        return () => {
            document.removeEventListener('keydown', taste);
            document.removeEventListener('mousedown', daneben);
            window.removeEventListener('blur', inEinbettung);
        };
    }, [onSchliessen, rahmen]);

    const leer = data !== null && data.totalCount === 0 && data.recentItems.length === 0;

    return (
        <div
            ref={fenster}
            id={id}
            role="dialog"
            aria-label="Benachrichtigungen"
            tabIndex={-1}
            className="absolute right-0 top-full z-50 mt-2 flex max-h-[calc(100dvh-6rem)] w-[25rem] flex-col overflow-hidden rounded-lg border border-slate-200 bg-white text-left shadow-lg focus:outline-none"
        >
            <div className="min-h-0 overflow-y-auto">
                {status === 'laden' && <Ladezustand kompakt />}
                {status === 'fehler' && <Fehlerzustand kompakt onNeuLaden={() => { fenster.current?.focus(); onNeuLaden(); }} />}
                {status === 'bereit' && leer && <Leerzustand kompakt />}
                {status === 'bereit' && data && !leer && <Inhalt data={data} />}
            </div>
            <Link to={BENACHRICHTIGUNGEN_PFAD} className={cn(ZEILE, 'shrink-0 justify-center border-t border-slate-200 py-3 font-medium text-rose-700')}>
                Alle anzeigen
            </Link>
        </div>
    );
}

function Inhalt({ data }: { data: NotificationSummary }) {
    const aufgaben = data.recentItems.filter(i => i.art === 'ZU_TUN').slice(0, AUFGABEN_IM_FENSTER);
    const weitere = data.zuTunCount - aufgaben.length;
    const neuigkeiten = neuigkeitenJeArt(data);
    return (
        <>
            <Teil titel="Zu tun" anzahl={data.zuTunCount} auffaellig leerText="Nichts zu tun.">
                {aufgaben.map(item => <AufgabenZeile key={item.id} item={item} />)}
                {weitere > 0 && (
                    <li>
                        <Link to={BENACHRICHTIGUNGEN_PFAD} className={cn(ZEILE, 'pl-[3.75rem] text-rose-700')}>
                            {zahl(weitere)} {aufgaben.length > 0 ? 'weitere' : 'offen'}
                        </Link>
                    </li>
                )}
            </Teil>
            <div className="border-t border-slate-200" />
            <Teil titel="Neuigkeiten" anzahl={data.neuigkeitenCount} leerText="Nichts Neues.">
                {neuigkeiten.map(({ schluessel, titel, icon, link, kategorien, items }) => (
                    <li key={schluessel}>
                        <Link
                            to={hatZiel(link) ? link : aufDerSeite(kategorien[0] ? themaVonKategorie(kategorien[0]) : themaVonEintrag(items[0].type))}
                            className={cn(ZEILE, 'text-slate-700')}
                        >
                            <ZeilenIcon icon={icon} />
                            <span className="min-w-0 flex-1 tabular-nums">{titel}</span>
                            <ChevronRight aria-hidden="true" className="h-4 w-4 shrink-0 text-slate-400" />
                        </Link>
                    </li>
                ))}
            </Teil>
        </>
    );
}

function Teil({ titel, anzahl, auffaellig = false, leerText, children }: {
    titel: string;
    anzahl: number;
    auffaellig?: boolean;
    leerText: string;
    children: ReactNode;
}) {
    const id = useId();
    return (
        <section aria-labelledby={id} className="py-2">
            <div className="flex items-center gap-2 px-4 py-1.5">
                <h2 id={id} className="text-sm font-semibold text-slate-900">{titel}</h2>
                {anzahl > 0 && <AnzahlMarke anzahl={anzahl} auffaellig={auffaellig} />}
            </div>
            {anzahl > 0 ? <ul>{children}</ul> : <p className="px-4 pb-2 text-sm text-slate-600">{leerText}</p>}
        </section>
    );
}

function AufgabenZeile({ item }: { item: RecentItemDto }) {
    const titel = item.title || 'Meldung';
    return (
        <li>
            <Link to={hatZiel(item.link) ? item.link : aufDerSeite(themaVonEintrag(item.type))} className={ZEILE}>
                <ZeilenIcon icon={iconFuerEintrag(item.type)} dringend={item.dringend} />
                <span className="min-w-0 flex-1">
                    <span className="block truncate font-medium text-slate-900" title={titel} data-kuerzung-erlaubt="Titel steht im Tooltip und auf der Seite">{titel}</span>
                    {(item.subtitle || item.dringend) && (
                        <span
                            className={cn('line-clamp-2', item.dringend ? 'text-red-700' : 'text-slate-600')}
                            title={item.subtitle}
                            data-kuerzung-erlaubt="Untertitel steht im Tooltip und auf der Seite"
                        >
                            {item.dringend && <span className="font-semibold">Dringend</span>}
                            {item.dringend && item.subtitle && ' · '}
                            {item.subtitle}
                        </span>
                    )}
                </span>
                <ChevronRight aria-hidden="true" className="h-4 w-4 shrink-0 text-slate-400" />
            </Link>
        </li>
    );
}
