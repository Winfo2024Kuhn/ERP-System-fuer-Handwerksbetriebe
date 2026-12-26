import { Link } from 'react-router-dom';
import { CalendarDays, CalendarRange, ClipboardCheck, ExternalLink, StickyNote, User } from 'lucide-react';
import { useAuth } from '../../auth/AuthContext';
import { DetailZeile } from './detailTeile';
import type { AbwesenheitBlock, Feiertag } from './kalenderTypen';
import { anzahlTage, datumLang, zeitraumText } from './kalenderZeit';

/** Status eines Urlaubsantrags in Handwerker-Sprache. */
const ANTRAG_STATUS: Record<string, string> = {
    OFFEN: 'beantragt',
    GENEHMIGT: 'genehmigt',
    ABGELEHNT: 'abgelehnt',
    STORNIERT: 'storniert',
};

function antragStatusText(status: string): string {
    return ANTRAG_STATUS[status] ?? status.toLowerCase();
}

/**
 * Urlaub, Krankheit, Fortbildung, Zeitausgleich: Person, Zeitraum, Tage,
 * Antrag und Notiz. „Abwesend“ (Grund nicht sichtbar) zeigt nur Person und Zeitraum.
 */
export function AbwesenheitDetailInhalt({ block }: { block: AbwesenheitBlock }) {
    // Anträge anderer sieht nur ein Admin; alle übrigen landen auf derselben Seite bei ihren eigenen.
    const { isAdmin } = useAuth();
    const nurGrob = block.art === 'ABWESEND';
    return (
        <div className="divide-y divide-slate-100">
            <DetailZeile Icon={User} beschriftung="Person">{block.mitarbeiterName}</DetailZeile>
            <DetailZeile Icon={CalendarRange} beschriftung="Zeitraum">
                <span className="tabular-nums">{zeitraumText(block.von, block.bis)}</span>
                {!nurGrob && <span className="block text-slate-500">{anzahlTage(block.tage)} abwesend</span>}
            </DetailZeile>
            {!nurGrob && block.antragStatus && (
                <DetailZeile Icon={ClipboardCheck} beschriftung="Antrag">{antragStatusText(block.antragStatus)}</DetailZeile>
            )}
            {!nurGrob && block.notiz && (
                <DetailZeile Icon={StickyNote} beschriftung="Notiz"><p className="whitespace-pre-line">{block.notiz}</p></DetailZeile>
            )}
            {!nurGrob && block.urlaubsantragId != null && isAdmin && (
                <div className="pt-4">
                    <Link
                        to="/urlaubsantraege"
                        className="inline-flex items-center gap-1.5 rounded-lg text-sm font-medium text-rose-700 hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                    >
                        <ExternalLink aria-hidden="true" className="h-4 w-4" />
                        Urlaubsanträge öffnen
                    </Link>
                </div>
            )}
        </div>
    );
}

/** Feiertag: Datum und ob ganzer oder halber Tag frei ist. */
export function FeiertagDetailInhalt({ feiertag }: { feiertag: Feiertag }) {
    return (
        <div className="divide-y divide-slate-100">
            <DetailZeile Icon={CalendarDays} beschriftung="Datum">{datumLang(feiertag.datum)}</DetailZeile>
            <DetailZeile Icon={CalendarRange} beschriftung="Arbeitszeit">{feiertag.halbTag ? 'Halber Tag frei' : 'Ganzer Tag frei'}</DetailZeile>
        </div>
    );
}
