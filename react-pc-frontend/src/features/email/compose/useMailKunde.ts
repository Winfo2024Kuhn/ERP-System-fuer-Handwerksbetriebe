import { useEffect, useMemo } from 'react';
import type { EmailZuordnung } from '../../../components/EmailZuordnungSearchModal';
import { useToast } from '../../../components/ui/toast';
import { hauptansprechpartner } from '../../ansprechpartner/kundenAnsprechpartner';
import type { EmpfaengerKunde } from './useEmpfaenger';
import { useKundenAnsprechpartner } from './useKundenAnsprechpartner';
import { useVorgangDaten } from './useVorgangDaten';

const LADEFEHLER = 'Die Kundendaten konnten nicht geladen werden. Prüf bitte den Empfänger.';

/**
 * Kunde, zu dem die Mail gehört: verknüpfter Vorgang, Ansprechpartner und der daraus
 * folgende Empfänger-Vorschlag. Der Vorschlag gilt erst, wenn beides geladen ist (`kunde.bereit`).
 */
export function useMailKunde(zuordnung: EmailZuordnung | null, props: Parameters<typeof useVorgangDaten>[1], antwort: boolean) {
    const toast = useToast();
    const vorgang = useVorgangDaten(zuordnung, props);
    // Beim Antworten steht der Empfänger fest, die Auswahl der Person entfällt.
    const { liste: personen, laedt: personenLaden } = useKundenAnsprechpartner(antwort ? undefined : vorgang.kundeId);

    const bekannteAdressen = useMemo(
        () => [...vorgang.availableEmails, ...(personen ?? []).flatMap(person => person.email ?? [])],
        [vorgang.availableEmails, personen]);

    const kunde: EmpfaengerKunde = {
        vorgang: vorgang.schluessel,
        kunde: vorgang.kundeId ? `KUNDE-${vorgang.kundeId}` : vorgang.schluessel,
        vorschlag: (hauptansprechpartner(personen ?? [])?.email || vorgang.kundenEmails[0]) ?? '',
        bereit: !vorgang.laedt && !personenLaden,
    };

    const { fehlgeschlagen } = vorgang;
    useEffect(() => { if (fehlgeschlagen && !antwort) toast.error(LADEFEHLER); }, [fehlgeschlagen, antwort, toast]);

    return { vorgang, personen, kunde, bekannteAdressen };
}
