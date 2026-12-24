import { firmaPfad } from '../firma/firmaThemen';
import { produktiveStundenLink } from '../mitarbeiter/produktiveStunden';
import type { DatenLuecke } from './stundensatzTypen';

export interface BehebenZiel {
    pfad: string;
    text: string;
}

/** Wohin der Knopf „Beheben“ einer Datenlücke führt; `null` bei unbekannter Art. */
export function behebenZiel(luecke: DatenLuecke, jahr: number): BehebenZiel | null {
    switch (luecke.art) {
        case 'ARBEITSZEITEN_FEHLEN':
            return { pfad: '/zeitkonten', text: 'Arbeitszeit hinterlegen' };
        case 'LOHNABRECHNUNGEN_FEHLEN':
        case 'LOHNABRECHNUNGEN_UNVOLLSTAENDIG':
            return { pfad: firmaPfad('steuerberater', 'lohnabrechnungen'), text: 'Lohnabrechnungen ansehen' };
        case 'ZEITBUCHUNGEN_FEHLEN': {
            const parameter = new URLSearchParams({ mitarbeiterId: String(luecke.mitarbeiterId), jahr: String(jahr) });
            return { pfad: `/zeitbuchungen?${parameter.toString()}`, text: 'Zeiten ansehen' };
        }
        case 'PRODUKTIVE_STUNDEN_FEHLEN':
            return { pfad: produktiveStundenLink(luecke.mitarbeiterId), text: 'Stunden pro Woche angeben' };
        default:
            return null;
    }
}
