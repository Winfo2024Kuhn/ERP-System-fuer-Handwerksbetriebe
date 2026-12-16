import { Coffee, Hammer, type LucideIcon } from 'lucide-react';
import { KALENDER_ARTEN, farbFlaeche } from '../kalender/kalenderArten';
import { istAbwesenheitTyp, type Buchung } from './kalenderTypen';
import { buchungProjektText } from './buchungProjekt';

const PAUSE_FARBE = '#d97706';
const ARBEIT_FARBE = '#e11d48';

function darstellung(buchung: Buchung): { text: string; farbe: string; Icon: LucideIcon } {
    if (istAbwesenheitTyp(buchung.typ)) {
        const art = KALENDER_ARTEN[buchung.typ];
        return { text: art.bezeichnung, farbe: art.farbe, Icon: art.Icon };
    }
    if (buchung.typ === 'PAUSE') return { text: 'Pause', farbe: PAUSE_FARBE, Icon: Coffee };
    return { text: buchungProjektText(buchung) || 'Arbeit', farbe: ARBEIT_FARBE, Icon: Hammer };
}

/**
 * Eine Buchung als kurze Zeile im Monatsraster der Zeiterfassung.
 * Abwesenheiten in Farbe und Icon aus `features/kalender/kalenderArten.ts`,
 * damit Zeit-Kalender und Termin-Kalender gleich aussehen.
 */
export function BuchungKurz({ buchung }: { buchung: Buchung }) {
    const { text, farbe, Icon } = darstellung(buchung);
    return (
        <div
            className="flex items-center gap-1 truncate rounded border-l-2 px-1.5 py-1 text-xs font-medium text-slate-800"
            style={{ borderLeftColor: farbe, backgroundColor: farbFlaeche(farbe) }}
            title={text}
            data-kuerzung-erlaubt=""
        >
            <Icon aria-hidden="true" className="h-3 w-3 shrink-0" style={{ color: farbe }} />
            <span className="truncate" data-kuerzung-erlaubt="">{text}</span>
        </div>
    );
}
