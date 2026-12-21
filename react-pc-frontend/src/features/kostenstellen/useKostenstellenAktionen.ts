import { useState } from 'react';
import { apiAnfrage, fehlerText } from '../../lib/apiFehler';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';

interface Benannt { id: number; bezeichnung: string }

/** Text der Rückfrage vor dem Löschen: was passiert, was bleibt, wie es zurückgeht. */
export function loeschenText(bezeichnung: string): string {
    return `Die Kostenstelle „${bezeichnung}“ wird ausgeblendet. Bisherige Buchungen bleiben erhalten. `
        + 'Unter „Gelöschte Kostenstellen“ lässt sie sich wiederherstellen.';
}

/**
 * Aktionen der Übersicht: löschen (mit Rückfrage), wiederherstellen, Standard-Kostenstellen anlegen.
 * Jede Aktion meldet Erfolg und Fehler als Toast und lässt danach über `neuLaden` beide Listen neu holen.
 */
export function useKostenstellenAktionen(neuLaden: () => void) {
    const toast = useToast();
    const confirm = useConfirm();
    const [wiederherstellendeId, setWiederherstellendeId] = useState<number | null>(null);
    const [legtStandardAn, setLegtStandardAn] = useState(false);

    const sende = (url: string, method: 'POST' | 'DELETE', erfolg: string, fehler: string) =>
        apiAnfrage(url, { method }, fehler)
            .then(() => {
                toast.success(erfolg);
                neuLaden();
            })
            .catch((err: unknown) => toast.error(fehlerText(err, fehler)));

    const loeschen = async (ks: Benannt) => {
        const bestaetigt = await confirm({
            title: 'Kostenstelle löschen',
            message: loeschenText(ks.bezeichnung),
            variant: 'danger',
            confirmLabel: 'Kostenstelle löschen',
            standardFokus: 'abbrechen',
        });
        if (!bestaetigt) return;
        await sende(`/api/firma/kostenstellen/${encodeURIComponent(ks.id)}`, 'DELETE',
            `Kostenstelle „${ks.bezeichnung}“ gelöscht.`, `Die Kostenstelle „${ks.bezeichnung}“ konnte nicht gelöscht werden.`);
    };

    const wiederherstellen = (ks: Benannt) => {
        if (wiederherstellendeId !== null) return;
        setWiederherstellendeId(ks.id);
        void sende(`/api/firma/kostenstellen/${encodeURIComponent(ks.id)}/wiederherstellen`, 'POST',
            `Kostenstelle „${ks.bezeichnung}“ wiederhergestellt.`, `Die Kostenstelle „${ks.bezeichnung}“ konnte nicht wiederhergestellt werden.`)
            .finally(() => setWiederherstellendeId(null));
    };

    const standardAnlegen = () => {
        if (legtStandardAn) return;
        setLegtStandardAn(true);
        void sende('/api/firma/kostenstellen/init', 'POST',
            'Standard-Kostenstellen gespeichert.', 'Die Standard-Kostenstellen konnten nicht gespeichert werden.')
            .finally(() => setLegtStandardAn(false));
    };

    return { loeschen, wiederherstellen, wiederherstellendeId, standardAnlegen, legtStandardAn };
}
