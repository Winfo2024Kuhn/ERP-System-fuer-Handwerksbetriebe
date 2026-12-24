import { useEffect, useId, useRef, type MouseEvent, type ReactNode } from 'react';
import { cn } from '../../lib/utils';
import { Kennzeichen } from '../ui/reiter';
import { Select } from '../ui/select-custom';
import { alleThemen, type ThemenEintrag, type ThemenGruppe } from './themen';

interface ThemenRahmenProps {
    gruppen: ThemenGruppe[];
    aktiv: string;
    onWechsel: (id: string) => void;
    /** Adresse eines Themas, damit die Einträge echte Links sind (kopieren, neuer Tab). */
    hrefFuer: (id: string) => string;
    /** Name des Verzeichnisses, z. B. „Themen der Zeiterfassung“. */
    ariaLabel: string;
    /** Rechts genau das eine offene Thema. */
    children: ReactNode;
}

/**
 * Seitenaufbau „Verzeichnis links, ein Thema rechts“ unter einer Reiterleiste.
 *
 * <p>Das Verzeichnis bleibt beim Scrollen stehen und scrollt bei vielen
 * Einträgen in sich. Unter `lg` wird daraus eine Auswahl über dem Inhalt.
 * Gibt es nur ein Thema, bekommt es die ganze Breite. Die Adresse kennt der
 * Aufrufer: Er liefert `hrefFuer` und wechselt in `onWechsel`.</p>
 */
export function ThemenRahmen({ gruppen, aktiv, onWechsel, hrefFuer, ariaLabel, children }: ThemenRahmenProps) {
    const inhalt = useRef<HTMLDivElement>(null);
    const letztes = useRef(aktiv);
    // Wer weit unten war, soll das neue Thema von oben sehen.
    useEffect(() => {
        if (letztes.current === aktiv) return;
        letztes.current = aktiv;
        const el = inhalt.current;
        if (el && el.getBoundingClientRect().top < 0) el.scrollIntoView?.({ block: 'start' });
    }, [aktiv]);

    const themen = alleThemen(gruppen);
    const verzeichnis = useRef<HTMLElement>(null);
    // Bei langen Listen (z. B. 20 Abteilungen) den offenen Eintrag in Sicht holen, auch wenn die Liste erst
    // nachgeladen wird. Nur das Verzeichnis scrollt, nicht die Seite.
    useEffect(() => {
        const nav = verzeichnis.current;
        const eintrag = nav?.querySelector('[aria-current]')?.getBoundingClientRect();
        if (!nav || !eintrag) return;
        const sicht = nav.getBoundingClientRect();
        if (eintrag.bottom > sicht.bottom) nav.scrollTop += eintrag.bottom - sicht.bottom;
        else if (eintrag.top < sicht.top) nav.scrollTop -= sicht.top - eintrag.top;
    }, [aktiv, themen.length]);

    if (themen.length <= 1) return <div ref={inhalt} className="min-w-0">{children}</div>;

    return (
        <div className="grid items-start gap-4 lg:grid-cols-[15rem_minmax(0,1fr)] lg:gap-6">
            <Select
                className="lg:hidden"
                aria-label={ariaLabel}
                value={aktiv}
                onChange={onWechsel}
                options={gruppen.flatMap((g) => g.eintraege.map((t) => ({ value: t.id, label: t.label, gruppe: g.titel })))}
            />
            <nav ref={verzeichnis} aria-label={ariaLabel} className="-m-1 hidden space-y-4 p-1 lg:sticky lg:top-0 lg:block lg:max-h-[max(16rem,calc(100dvh-25.5rem))] lg:overflow-y-auto">
                {gruppen.filter((g) => g.eintraege.length > 0).map((gruppe, i) => (
                    <Gruppe key={gruppe.titel ?? i} gruppe={gruppe} aktiv={aktiv} onWechsel={onWechsel} hrefFuer={hrefFuer} />
                ))}
            </nav>
            <div ref={inhalt} className="min-w-0">{children}</div>
        </div>
    );
}

type Auswahl = Pick<ThemenRahmenProps, 'aktiv' | 'onWechsel' | 'hrefFuer'>;

function Gruppe({ gruppe, ...auswahl }: { gruppe: ThemenGruppe } & Auswahl) {
    const titelId = useId();
    return (
        <div>
            {gruppe.titel && <p id={titelId} className="mb-1 px-3 text-xs font-semibold text-slate-500">{gruppe.titel}</p>}
            <ul aria-labelledby={gruppe.titel ? titelId : undefined} className="space-y-0.5">
                {gruppe.eintraege.map((t) => <li key={t.id}><Eintrag thema={t} {...auswahl} /></li>)}
            </ul>
        </div>
    );
}

function Eintrag({ thema, aktiv, onWechsel, hrefFuer }: { thema: ThemenEintrag } & Auswahl) {
    const istAktiv = thema.id === aktiv;

    const beiKlick = (event: MouseEvent) => {
        // Strg-/Cmd-/Umschalt-Klick öffnet wie gewohnt einen neuen Tab oder ein neues Fenster.
        if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
        event.preventDefault();
        if (!istAktiv) onWechsel(thema.id);
    };
    return (
        <a
            href={hrefFuer(thema.id)}
            aria-current={istAktiv ? 'true' : undefined}
            onClick={beiKlick}
            className={cn(
                'block rounded-r-md border-l-2 px-3 py-1.5 text-sm transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                istAktiv
                    ? 'border-rose-600 bg-white font-semibold text-slate-900 shadow-sm'
                    : 'border-transparent font-medium text-slate-700 hover:border-slate-300 hover:bg-slate-100',
            )}
        >
            <span className="flex items-center gap-2">
                <span className="min-w-0 [overflow-wrap:anywhere]">{thema.label}</span>
                {thema.kennzeichen && <Kennzeichen {...thema.kennzeichen} />}
            </span>
            {thema.stand && <span className="mt-0.5 block text-xs font-normal text-slate-500 [overflow-wrap:anywhere]">{thema.stand}</span>}
        </a>
    );
}
