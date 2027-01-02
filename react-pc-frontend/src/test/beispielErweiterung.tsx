import { Hammer } from 'lucide-react';
import type { Erweiterung, ErweiterungsMenuepunkt } from '../erweiterungen/typen';

/** Erfundene Erweiterung für Tests. Echte Erweiterungen liegen nie in diesem Repo. */
export function beispielErweiterung(teile: Partial<Erweiterung> = {}): Erweiterung {
    return {
        name: 'beispiel',
        seiten: [{ pfad: '/erweiterungen/beispiel/planung', seite: () => <p>Seite Planung</p> }],
        menue: [beispielMenuepunkt()],
        ...teile,
    };
}

export function beispielMenuepunkt(teile: Partial<ErweiterungsMenuepunkt> = {}, pfad = 'planung', name = 'Werkplanung'): ErweiterungsMenuepunkt {
    return {
        kategorie: 'Projektmanagement',
        gruppe: 'Planung',
        eintrag: { name, href: `/erweiterungen/beispiel/${pfad}`, icon: Hammer },
        ...teile,
    };
}
