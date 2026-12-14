import { Link } from 'react-router-dom';
import {
    AlignLeft, Briefcase, CalendarDays, ChevronRight, Clock, FileText, Link2, Loader2, Lock, Pencil, Trash2, Truck, User, UserPen, Users,
    type LucideIcon,
} from 'lucide-react';
import { Button } from '../../components/ui/button';
import { DetailZeile } from './detailTeile';
import type { Termin } from './kalenderTypen';
import { datumLang, uhrzeitText } from './kalenderZeit';

const NUR_LESEN_HINWEIS = 'Diesen Termin können nur der Ersteller, die Teilnehmer und Admins ändern.';

/** Fehlt die Angabe (älterer Server), bleibt der Termin wie bisher bearbeitbar. */
const darfTerminBearbeiten = (termin: Termin) => termin.darfBearbeiten !== false;

interface Verknuepfung {
    art: string;
    name: string;
    ziel: string;
    Icon: LucideIcon;
}

function verknuepfungen(t: Termin): Verknuepfung[] {
    const liste: Verknuepfung[] = [];
    if (t.projektId) liste.push({ art: 'Projekt', name: t.projektName || `Projekt ${t.projektId}`, ziel: `/projekte?projektId=${encodeURIComponent(t.projektId)}`, Icon: Briefcase });
    if (t.kundeId) liste.push({ art: 'Kunde', name: t.kundeName || `Kunde ${t.kundeId}`, ziel: `/kunden?kundeId=${encodeURIComponent(t.kundeId)}`, Icon: User });
    if (t.lieferantId) liste.push({ art: 'Lieferant', name: t.lieferantName || `Lieferant ${t.lieferantId}`, ziel: `/lieferanten?lieferantId=${encodeURIComponent(t.lieferantId)}`, Icon: Truck });
    if (t.anfrageId) liste.push({ art: 'Anfrage', name: t.anfrageBetreff || `Anfrage ${t.anfrageId}`, ziel: `/anfragen?anfrageId=${encodeURIComponent(t.anfrageId)}`, Icon: FileText });
    return liste;
}

/** Angaben eines Termins im Seitenpanel. */
export function TerminDetailInhalt({ termin }: { termin: Termin }) {
    const uhrzeit = uhrzeitText(termin);
    const links = verknuepfungen(termin);
    return (
        <div>
            {!darfTerminBearbeiten(termin) && (
                <p role="note" className="mb-4 flex items-start gap-2 rounded-lg border border-slate-200 bg-slate-50 p-3 text-sm text-slate-700">
                    <Lock aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" />
                    {NUR_LESEN_HINWEIS}
                </p>
            )}
            <div className="divide-y divide-slate-100">
                <DetailZeile Icon={CalendarDays} beschriftung="Datum">{datumLang(termin.datum)}</DetailZeile>
                <DetailZeile Icon={Clock} beschriftung="Uhrzeit">
                    <span className="tabular-nums">{uhrzeit ? `${uhrzeit} Uhr` : 'Ganztägig'}</span>
                </DetailZeile>
                {termin.beschreibung && (
                    <DetailZeile Icon={AlignLeft} beschriftung="Beschreibung">
                        <p className="whitespace-pre-line">{termin.beschreibung}</p>
                    </DetailZeile>
                )}
                <DetailZeile Icon={Users} beschriftung="Teilnehmer">
                    {termin.teilnehmer.length > 0 ? (
                        <ul className="space-y-0.5">{termin.teilnehmer.map(t => <li key={t.id}>{t.name}</li>)}</ul>
                    ) : 'Keine Teilnehmer'}
                </DetailZeile>
                <DetailZeile Icon={UserPen} beschriftung="Erstellt von">{termin.erstellerName || 'Firmentermin'}</DetailZeile>
                {links.length > 0 && (
                    <DetailZeile Icon={Link2} beschriftung="Verknüpft mit">
                        <ul className="mt-1 space-y-1.5">
                            {links.map(v => (
                                <li key={v.art}>
                                    <Link
                                        to={v.ziel}
                                        className="group flex items-center gap-2 rounded-lg border border-slate-200 px-3 py-2 transition-colors hover:border-rose-200 hover:bg-rose-50 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                                    >
                                        <v.Icon aria-hidden="true" className="h-4 w-4 shrink-0 text-slate-400 group-hover:text-rose-600" />
                                        <span className="min-w-0 flex-1">
                                            <span className="block text-xs text-slate-500">{v.art}</span>
                                            <span className="block font-medium text-slate-900">{v.name}</span>
                                        </span>
                                        <ChevronRight aria-hidden="true" className="h-4 w-4 shrink-0 text-slate-300 group-hover:text-rose-600" />
                                    </Link>
                                </li>
                            ))}
                        </ul>
                    </DetailZeile>
                )}
            </div>
        </div>
    );
}

interface TerminDetailFussProps {
    termin: Termin;
    loescht: boolean;
    onBearbeiten: () => void;
    onLoeschen: () => void;
}

/** Aktionen unten im Panel, nur wer den Termin ändern darf. */
export function TerminDetailFuss({ termin, loescht, onBearbeiten, onLoeschen }: TerminDetailFussProps) {
    if (!darfTerminBearbeiten(termin)) return null;
    return (
        <>
            <Button size="sm" onClick={onBearbeiten} disabled={loescht}>
                <Pencil aria-hidden="true" className="mr-1.5 h-4 w-4" />
                Bearbeiten
            </Button>
            <Button size="sm" variant="ghost" onClick={onLoeschen} disabled={loescht} className="ml-auto text-red-600 hover:bg-red-50 hover:text-red-700">
                {loescht
                    ? <Loader2 aria-hidden="true" className="mr-1.5 h-4 w-4 motion-safe:animate-spin" />
                    : <Trash2 aria-hidden="true" className="mr-1.5 h-4 w-4" />}
                Löschen
            </Button>
        </>
    );
}
