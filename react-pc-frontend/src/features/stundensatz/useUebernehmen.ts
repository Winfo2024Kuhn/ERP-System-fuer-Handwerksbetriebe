import { useState } from 'react';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { uebernehmeStundensatz } from './stundensatzApi';
import { formatSatz } from './stundensatzFormat';
import type { StundensatzErgebnis } from './stundensatzTypen';

/** „Auf alle Arbeitsgänge übernehmen“: Rückfrage mit Satz und Jahr, dann POST und Ergebnis-Toast. */
export function useUebernehmen(ergebnis: StundensatzErgebnis) {
    const bestaetige = useConfirm();
    const toast = useToast();
    const [laeuft, setLaeuft] = useState(false);
    const { jahr } = ergebnis;

    const uebernehmen = async () => {
        const ok = await bestaetige({
            title: `Stundensatz für ${jahr} übernehmen`,
            message: `Der Verkaufspreis von ${formatSatz(ergebnis.verkaufspreisProStunde)} € pro Stunde, plus Auf- oder Abschlag der Abteilung, `
                + `wird bei allen Arbeitsgängen für ${jahr} eingetragen. Ein schon eingetragener Satz für ${jahr} wird überschrieben.`,
            confirmLabel: 'Stundensatz übernehmen',
            variant: 'warning',
        });
        if (!ok) return;
        setLaeuft(true);
        try {
            const antwort = await uebernehmeStundensatz(jahr);
            toast.success(`Stundensatz ${formatSatz(antwort.satz)} € für ${antwort.aktualisierteArbeitsgaenge} Arbeitsgänge in ${antwort.jahr} eingetragen.`);
        } catch (e) {
            toast.error(fehlerText(e, 'Der Stundensatz konnte nicht übernommen werden.'));
        } finally {
            setLaeuft(false);
        }
    };

    return { uebernehmen, laeuft };
}
