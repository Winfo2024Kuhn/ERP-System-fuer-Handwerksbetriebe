import { Link } from 'react-router-dom';
import { CalendarClock, CheckCircle2, ExternalLink, Home, Inbox, Loader2, RotateCcw, User } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { DetailZeile } from './detailTeile';
import type { Termin } from './kalenderTypen';
import { datumKurz, datumLang } from './kalenderZeit';

/** Link, der aussieht wie der Hauptknopf (eine Aktion je Panel). */
const HAUPT_LINK = 'inline-flex items-center justify-center gap-2 rounded border border-rose-600 bg-rose-600 px-3 py-1.5 text-sm text-white transition-colors '
    + 'hover:bg-rose-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-1';

/** „15.12.2026 um 10:12 Uhr“ aus `2026-12-15T10:12:00`. */
function erledigtText(erledigtAm: string): string {
    const [datum, zeit] = erledigtAm.split('T');
    return zeit ? `${datumKurz(datum)} um ${zeit.slice(0, 5)} Uhr` : datumKurz(datum);
}

/**
 * Rückmelde-Termin einer Website-Anfrage: Kunde, Bauvorhaben, Eingang und bis
 * wann man sich melden sollte. Erledigte zeigen, seit wann.
 */
export function AnfrageFristDetailInhalt({ termin }: { termin: Termin }) {
    const kunde = termin.kundeName;
    return (
        <div>
            {termin.erledigtAm && (
                <p role="note" className="mb-4 flex items-start gap-2 rounded-lg border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-800">
                    <CheckCircle2 aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />
                    Erledigt am {erledigtText(termin.erledigtAm)}.
                </p>
            )}
            <div className="divide-y divide-slate-100">
                <DetailZeile Icon={User} beschriftung="Kunde">{kunde || 'Nicht angegeben'}</DetailZeile>
                <DetailZeile Icon={Home} beschriftung="Bauvorhaben">{termin.anfrageBetreff || 'Nicht angegeben'}</DetailZeile>
                {termin.anfrageEingangAm && (
                    <DetailZeile Icon={Inbox} beschriftung="Eingegangen am">{datumLang(termin.anfrageEingangAm)}</DetailZeile>
                )}
                <DetailZeile Icon={CalendarClock} beschriftung="Zurückmelden bis">{datumLang(termin.datum)}</DetailZeile>
            </div>
        </div>
    );
}

interface AnfrageFristFussProps {
    termin: Termin;
    speichert: boolean;
    onErledigt: (erledigt: boolean) => void;
}

/** Wohin der Hauptknopf führt: zur Anfrage, oder nach der Übernahme zum Projekt. */
function ziel(termin: Termin): { text: string; pfad: string } | null {
    if (termin.anfrageId != null) return { text: 'Anfrage öffnen', pfad: `/anfragen?anfrageId=${encodeURIComponent(termin.anfrageId)}` };
    if (termin.projektId != null) return { text: 'Projekt öffnen', pfad: `/projekte?projektId=${encodeURIComponent(termin.projektId)}` };
    return null;
}

/** „Anfrage öffnen“ (bzw. „Projekt öffnen“) und „Als erledigt markieren“ bzw. „Wieder öffnen“. */
export function AnfrageFristFuss({ termin, speichert, onErledigt }: AnfrageFristFussProps) {
    const erledigt = !!termin.erledigtAm;
    const link = ziel(termin);
    return (
        <>
            {link && (
                <Link to={link.pfad} className={HAUPT_LINK}>
                    <ExternalLink aria-hidden="true" className="h-4 w-4" />
                    {link.text}
                </Link>
            )}
            <Button size="sm" variant="outline" onClick={() => onErledigt(!erledigt)} disabled={speichert} className="ml-auto">
                {speichert
                    ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" />
                    : erledigt ? <RotateCcw aria-hidden="true" className="h-4 w-4" /> : <CheckCircle2 aria-hidden="true" className="h-4 w-4" />}
                {erledigt ? 'Wieder öffnen' : 'Als erledigt markieren'}
            </Button>
        </>
    );
}
