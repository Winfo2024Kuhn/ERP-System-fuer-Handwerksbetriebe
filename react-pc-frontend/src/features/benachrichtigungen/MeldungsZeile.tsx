import type { MouseEvent } from 'react';
import { Check } from 'lucide-react';
import { Link } from 'react-router-dom';
import { Button, LinkKnopf } from '../../components/ui/button';
import { cn } from '../../lib/utils';
import { iconFuerEintrag, knopfText, untertitel, wegklickTexte, type IconKomponente } from './eintragArten';
import { WEGKLICK_KNOPF, fokusWeiter } from './fokus';
import { SicherungInfo } from './infos';
import { hatZiel, type RecentItemDto } from './meldungen';
import { zeitangabe } from './zeitpunkt';

/** Klassen für einen Titel, der die ganze (`relative`) Zeile anklickbar macht. Knöpfe darüber brauchen `relative z-10`. */
export const GANZE_ZEILE = 'after:absolute after:inset-0 focus:outline-none focus-visible:after:ring-2 focus-visible:after:ring-inset focus-visible:after:ring-rose-500';

export function ZeilenIcon({ icon: Icon, dringend = false }: { icon: IconKomponente; dringend?: boolean }) {
    return (
        <span className={cn(
            'flex h-8 w-8 shrink-0 items-center justify-center rounded-lg',
            dringend ? 'bg-red-50 text-red-600' : 'bg-slate-100 text-slate-500',
        )}>
            <Icon aria-hidden="true" className="h-4 w-4" />
        </span>
    );
}

/** Runder Knopf mit Haken für alles, was nur gelesen werden muss. */
export function GelesenKnopf({ was, onClick }: { was: string; onClick: () => void }) {
    return (
        <Button
            {...WEGKLICK_KNOPF}
            variant="ghost"
            size="sm"
            className="relative z-10 h-8 w-8 shrink-0 self-center px-0 py-0 text-slate-500 hover:text-rose-700"
            aria-label={`Als gelesen markieren: ${was}`}
            title="Als gelesen markieren"
            onClick={event => { fokusWeiter(event.currentTarget); onClick(); }}
        >
            <Check aria-hidden="true" className="h-4 w-4" />
        </Button>
    );
}

interface MeldungsZeileProps {
    item: RecentItemDto;
    /** Weggeklickt über den Knopf. */
    onWegklicken: (item: RecentItemDto) => void;
    /** Nur für Neuigkeiten: geöffnet und damit gelesen. Eine Aufgabe bleibt nach dem Öffnen stehen. */
    onGelesen?: (item: RecentItemDto) => void;
    /** Steht in einer aufgeklappten Sammelzeile, also eingerückt und ohne Symbol. */
    eingerueckt?: boolean;
}

/** Eine Meldung. Mit Ziel ist die ganze Zeile ein Link, ohne Ziel steht der vollständige Text da. */
export function MeldungsZeile({ item, onWegklicken, onGelesen, eingerueckt = false }: MeldungsZeileProps) {
    const titel = item.title || 'Meldung';
    const zeit = zeitangabe(item);
    // In einer aufgeklappten Sammelzeile („3 neue Lieferscheine“) ist die Art schon klar.
    const text = eingerueckt ? item.subtitle : untertitel(item);
    const aufgabe = item.art === 'ZU_TUN';
    const ziel = hatZiel(item.link) ? item.link : null;
    const wegklicken = wegklickTexte(item);

    const gelesen = (event: MouseEvent) => {
        if (!onGelesen) return;
        // Neuer Tab: Der Browser folgt dem Link erst nach diesem Klick, bis dahin muss die Zeile stehen bleiben.
        if (event.metaKey || event.ctrlKey || event.shiftKey || event.button === 1) setTimeout(() => onGelesen(item), 0);
        else onGelesen(item);
    };

    return (
        <li className={cn('relative flex items-start gap-3 py-3 pr-5', eingerueckt ? 'pl-16' : 'pl-5', ziel && 'transition-colors hover:bg-slate-50')}>
            {!eingerueckt && <ZeilenIcon icon={iconFuerEintrag(item.type)} dringend={item.dringend} />}
            <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center gap-x-3 gap-y-0.5">
                    <p className={cn('min-w-0 text-sm [overflow-wrap:anywhere]', aufgabe ? 'font-semibold text-slate-900' : 'font-medium text-slate-700')}>
                        {ziel ? (
                            <Link
                                to={ziel}
                                className={GANZE_ZEILE}
                                // Der Link liegt über der ganzen Zeile, nur sein Tooltip erscheint.
                                title={text || undefined}
                                onClick={gelesen}
                                onAuxClick={event => { if (event.button === 1) gelesen(event); }}
                            >
                                {titel}
                            </Link>
                        ) : titel}
                    </p>
                    {(item.type === 'SICHERUNG' || item.type === 'UPDATE') && <SicherungInfo />}
                    {zeit && <time dateTime={item.timestamp} className="text-xs tabular-nums text-slate-500">{zeit}</time>}
                </div>
                {(text || item.dringend) && (
                    <p
                        className={cn('mt-0.5 text-sm [overflow-wrap:anywhere]', ziel && 'line-clamp-2', item.dringend ? 'text-red-700' : 'text-slate-600')}
                        title={ziel ? undefined : text}
                        data-kuerzung-erlaubt={ziel ? 'Untertitel steht vollständig im Tooltip der Zeile' : undefined}
                    >
                        {item.dringend && <span className="font-semibold">Dringend</span>}
                        {item.dringend && text && ' · '}
                        {/* React setzt den Text als Text, HTML darin wird nie ausgeführt. */}
                        <span className={ziel ? undefined : 'whitespace-pre-line'}>{text}</span>
                    </p>
                )}
            </div>
            {aufgabe ? (
                <div className="relative z-10 flex shrink-0 items-center gap-2 self-center">
                    {ziel && (
                        <LinkKnopf to={ziel} variant="outline" size="sm" aria-label={`${knopfText(item.type)}: ${titel}`}>
                            {knopfText(item.type)}
                        </LinkKnopf>
                    )}
                    <Button
                        {...WEGKLICK_KNOPF}
                        variant="ghost"
                        size="sm"
                        className="min-w-[8.5rem] text-slate-600 hover:text-rose-700"
                        aria-label={`${wegklicken.text}: ${titel}`}
                        title={wegklicken.tooltip}
                        onClick={event => { fokusWeiter(event.currentTarget); onWegklicken(item); }}
                    >
                        {wegklicken.text}
                    </Button>
                </div>
            ) : (
                <GelesenKnopf was={titel} onClick={() => onWegklicken(item)} />
            )}
        </li>
    );
}
