import { useState } from 'react';
import { useVerzoegertesLoeschen } from '../../../hooks/useVerzoegertesLoeschen';
import { refreshNotifications } from '../../../lib/notificationRefresh';
import { LOESCH_FEHLER, type Abwesenheit } from './abwesenheitApi';

const schluessel = (id: number) => `abwesenheit:${id}`;

/** Löschen mit „Rückgängig“: Der Eintrag verschwindet sofort, das DELETE geht erst danach raus. */
export function useAbwesenheitLoeschen(urlFuer: (id: number) => string, onGeloescht?: () => void) {
    const { ausgeblendet, planen } = useVerzoegertesLoeschen();
    const [geloescht, setGeloescht] = useState<ReadonlySet<number>>(() => new Set());
    return {
        istSichtbar: ({ id }: Abwesenheit) => !geloescht.has(id) && !ausgeblendet.has(schluessel(id)),
        loesche: ({ id }: Abwesenheit) => planen({
            schluessel: schluessel(id), url: urlFuer(id), name: 'Abwesenheit', anzeige: 'Abwesenheit', fehlerText: LOESCH_FEHLER,
            onGeloescht: () => {
                setGeloescht((alt) => new Set(alt).add(id));
                refreshNotifications();
                onGeloescht?.();
            },
        }),
    };
}
