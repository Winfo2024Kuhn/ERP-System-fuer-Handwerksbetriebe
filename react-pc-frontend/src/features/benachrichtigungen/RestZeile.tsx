import { ArrowRight } from 'lucide-react';
import { Link } from 'react-router-dom';
import { cn } from '../../lib/utils';
import { anzahlText, iconFuerKategorie, kategorieName, zahl } from './eintragArten';
import { EMAIL_KATEGORIEN, hatZiel } from './meldungen';
import { GANZE_ZEILE, GelesenKnopf, ZeilenIcon } from './MeldungsZeile';
import type { Rest } from './zusammenfassen';

function text({ kategorie, angezeigt, weitere }: Rest) {
    if (angezeigt > 0) return `und ${zahl(weitere)} weitere`;
    // Bei E-Mails steht der Ordner daneben.
    return anzahlText(EMAIL_KATEGORIEN.includes(kategorie.type) ? { type: 'EMAILS', label: '' } : kategorie, weitere);
}

interface RestZeileProps {
    rest: Rest;
    eingerueckt?: boolean;
    /** Ganze Art als gelesen markieren; nur, wenn die Zeile allein für sie steht. */
    onGelesen?: () => void;
}

/** Der Server meldet mehr, als er mitschickt (z. B. 1.234 E-Mails): Hinweis mit Weg zur passenden Übersicht. */
export function RestZeile({ rest, eingerueckt = false, onGelesen }: RestZeileProps) {
    const { kategorie, angezeigt } = rest;
    const name = kategorieName(kategorie);
    const allein = angezeigt === 0 && !eingerueckt;
    const mitName = angezeigt > 0 || EMAIL_KATEGORIEN.includes(kategorie.type);
    return (
        <li className={cn('relative flex items-center gap-3 py-2.5 pr-5 text-sm', eingerueckt || !allein ? 'pl-16' : 'pl-5', hatZiel(kategorie.link) && 'transition-colors hover:bg-slate-50')}>
            {allein && <ZeilenIcon icon={iconFuerKategorie(kategorie.type)} />}
            <p className="min-w-0 flex-1 text-slate-700">
                <span className="font-medium tabular-nums">{text(rest)}</span>
                {mitName && name && <span className="text-slate-500"> · {name}</span>}
            </p>
            {hatZiel(kategorie.link) && (
                <Link to={kategorie.link} aria-label={`${name}: zur Übersicht`} className={cn('inline-flex items-center gap-1.5 text-rose-700', GANZE_ZEILE)}>
                    Zur Übersicht
                    <ArrowRight aria-hidden="true" className="h-4 w-4" />
                </Link>
            )}
            {onGelesen && <GelesenKnopf was={text(rest)} onClick={onGelesen} />}
        </li>
    );
}
