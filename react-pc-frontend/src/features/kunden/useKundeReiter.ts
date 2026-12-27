import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { anrufAusAdresse, ohneAnruf } from '../telefon/anrufLink';

export type KundeDetailTab = 'emails' | 'ansprechpartner' | 'anrufe' | 'projekte' | 'anfragen' | 'dokumente' | 'notizen';

/**
 * Gewählter Reiter der Kundenakte.
 *
 * - Ein verlinkter Anruf (`/kunden?kundeId=7&anruf=90`) startet im Reiter „Anrufe“.
 * - Ein Link auf die Ansprechpartner (`/kunden?kundeId=7&tab=ansprechpartner`, aus dem Kalender) startet dort.
 * - Kommt bei schon offener Akte ein neuer Link mit `anruf`, wechselt die Akte in die Anrufe.
 * - Die Hervorhebung gilt nur dort: Beim Wechsel auf einen anderen Reiter fliegt `anruf` aus der Adresse.
 * - Ein ausgeblendeter Reiter (`ausgeblendet`) fällt auf „E-Mails“ zurück.
 */
export function useKundeReiter(ausgeblendet: (tab: KundeDetailTab) => boolean) {
    const [searchParams, setSearchParams] = useSearchParams();
    const verlinkterAnruf = anrufAusAdresse(searchParams);
    const [gewaehlterTab, setGewaehlterTab] = useState<KundeDetailTab>(() => {
        if (verlinkterAnruf !== null) return 'anrufe';
        return searchParams.get('tab') === 'ansprechpartner' ? 'ansprechpartner' : 'emails';
    });
    const [gesehenerAnruf, setGesehenerAnruf] = useState(verlinkterAnruf);
    if (gesehenerAnruf !== verlinkterAnruf) {
        setGesehenerAnruf(verlinkterAnruf);
        if (verlinkterAnruf !== null) setGewaehlterTab('anrufe');
    }

    const setActiveTab = (tab: KundeDetailTab) => {
        setGewaehlterTab(tab);
        if (tab !== 'anrufe' && anrufAusAdresse(searchParams) !== null) setSearchParams(ohneAnruf(searchParams), { replace: true });
    };

    const activeTab: KundeDetailTab = ausgeblendet(gewaehlterTab) ? 'emails' : gewaehlterTab;
    return { activeTab, setActiveTab };
}
