import { useState } from 'react';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { uebernehmeStundensatz } from './stundensatzApi';
import { formatSatz, pluralWort } from './stundensatzFormat';
import type { StundensatzErgebnis } from './stundensatzTypen';

/**
 * Sätze übernehmen: alle Arbeitsgänge oder nur die zu niedrigen (Regel 13).
 * Rückfrage, dann POST, Ergebnis-Toast und `onUebernommen`, damit der Vergleich neu lädt.
 */
export function useUebernehmen(ergebnis: StundensatzErgebnis, onUebernommen?: () => void) {
    const bestaetige = useConfirm();
    const toast = useToast();
    const [laeuft, setLaeuft] = useState(false);
    const { jahr, anzahlZuNiedrig } = ergebnis;

    const frage = (nurErhoehen: boolean) => bestaetige(nurErhoehen
        ? {
            title: 'Zu niedrige Sätze erhöhen',
            message: `${anzahlZuNiedrig} ${pluralWort(anzahlZuNiedrig, 'Arbeitsgang bekommt', 'Arbeitsgänge bekommen')} für ${jahr} den vorgeschlagenen Satz. `
                + 'Höhere Sätze bleiben stehen. Schon gespeicherte Angebote und Rechnungen behalten ihre Preise.',
            confirmLabel: 'Sätze erhöhen',
            variant: 'warning',
        }
        : {
            title: `Stundensatz für ${jahr} übernehmen`,
            message: `Der Verkaufspreis von ${formatSatz(ergebnis.verkaufspreisProStunde)} € pro Stunde, plus Auf- oder Abschlag der Abteilung, `
                + `wird bei allen Arbeitsgängen für ${jahr} eingetragen. Ein schon eingetragener Satz für ${jahr} wird überschrieben.`,
            confirmLabel: 'Stundensatz übernehmen',
            variant: 'warning',
        });

    const uebernehmen = async (nurErhoehen = false) => {
        if (!await frage(nurErhoehen)) return;
        setLaeuft(true);
        try {
            const antwort = await uebernehmeStundensatz(jahr, nurErhoehen);
            const anzahl = antwort.aktualisierteArbeitsgaenge;
            toast.success(nurErhoehen
                ? `${anzahl} ${pluralWort(anzahl, 'Satz', 'Sätze')} für ${antwort.jahr} erhöht.`
                : `Stundensatz ${formatSatz(antwort.satz)} € für ${anzahl} Arbeitsgänge in ${antwort.jahr} eingetragen.`);
            onUebernommen?.();
        } catch (e) {
            toast.error(fehlerText(e, 'Der Stundensatz konnte nicht übernommen werden.'));
        } finally {
            setLaeuft(false);
        }
    };

    return { uebernehmen, laeuft };
}
