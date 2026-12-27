import { Link } from 'react-router-dom';
import { Building2, CalendarDays, ChevronRight, Contact, Truck, User, type LucideIcon } from 'lucide-react';
import { useZeiterfassungSichtbarkeit } from '../zeiterfassung/useZeiterfassungSichtbarkeit';
import { DetailZeile } from './detailTeile';
import type { Geburtstag } from './kalenderTypen';
import { parseLocalDate } from './kalenderZeit';

const WER: Record<Geburtstag['art'], string> = {
    MITARBEITER: 'Mitarbeiter',
    KUNDE: 'Kunde',
    KUNDE_ANSPRECHPARTNER: 'Ansprechpartner beim Kunden',
    LIEFERANT_ANSPRECHPARTNER: 'Ansprechpartner beim Lieferanten',
};

interface Ziel {
    text: string;
    pfad: string;
    Icon: LucideIcon;
}

/** Wohin der Link führt; Mitarbeiter nur für alle, die die Zeiterfassung sehen dürfen. */
function ziel(g: Geburtstag, darfMitarbeiter: boolean): Ziel | null {
    if (g.art === 'KUNDE' && g.kundeId != null) {
        return { text: 'Kunden öffnen', pfad: `/kunden?kundeId=${encodeURIComponent(g.kundeId)}`, Icon: User };
    }
    if (g.art === 'KUNDE_ANSPRECHPARTNER' && g.kundeId != null) {
        return { text: 'Kunden öffnen', pfad: `/kunden?kundeId=${encodeURIComponent(g.kundeId)}&tab=ansprechpartner`, Icon: User };
    }
    if (g.art === 'LIEFERANT_ANSPRECHPARTNER' && g.lieferantId != null) {
        return { text: 'Lieferanten öffnen', pfad: `/lieferanten?lieferantId=${encodeURIComponent(g.lieferantId)}&tab=ansprechpartner`, Icon: Truck };
    }
    if (g.art === 'MITARBEITER' && darfMitarbeiter) return { text: 'Mitarbeiter öffnen', pfad: '/mitarbeiter', Icon: Contact };
    return null;
}

/** „Donnerstag, 17. Dezember“: der Tag im Kalender, bewusst ohne Jahr und ohne Alter. */
const tagText = (datum: string) => parseLocalDate(datum).toLocaleDateString('de-DE', { weekday: 'long', day: 'numeric', month: 'long' });

/** Geburtstag: wer, welche Firma, welcher Tag und ein Link zur Person. Kein Alter. */
export function GeburtstagDetailInhalt({ geburtstag }: { geburtstag: Geburtstag }) {
    const darfMitarbeiter = useZeiterfassungSichtbarkeit() === true;
    const link = ziel(geburtstag, darfMitarbeiter);
    return (
        <div className="divide-y divide-slate-100">
            <DetailZeile Icon={CalendarDays} beschriftung="Tag">{tagText(geburtstag.datum)}</DetailZeile>
            <DetailZeile Icon={User} beschriftung="Wer">{WER[geburtstag.art] ?? 'Kontakt'}</DetailZeile>
            {geburtstag.firma && <DetailZeile Icon={Building2} beschriftung="Firma">{geburtstag.firma}</DetailZeile>}
            {link && (
                <div className="pt-4">
                    <Link
                        to={link.pfad}
                        className="group flex items-center gap-2 rounded-lg border border-slate-200 px-3 py-2 text-sm font-medium text-slate-900 transition-colors hover:border-rose-200 hover:bg-rose-50 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                    >
                        <link.Icon aria-hidden="true" className="h-4 w-4 shrink-0 text-slate-400 group-hover:text-rose-600" />
                        <span className="flex-1">{link.text}</span>
                        <ChevronRight aria-hidden="true" className="h-4 w-4 shrink-0 text-slate-300 group-hover:text-rose-600" />
                    </Link>
                </div>
            )}
        </div>
    );
}
