import { useState } from 'react';
import { useKonfliktMeldung } from '../../components/lock/useKonfliktMeldung';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { KEINE_VERBINDUNG, leseFehlermeldung } from '../../lib/apiFehler';
import { refreshNotifications } from '../../lib/notificationRefresh';
import { vornameNachname } from './ablauf';
import type { Krankmeldung } from './krankmeldung';

/** Urlaub zurückgeben und Gespräch vermerken. `nachher` holt den neuen Stand der Krankmeldung. */
export function useOffenePunkte(nachher: (id: number) => Promise<unknown>) {
    const toast = useToast();
    const confirm = useConfirm();
    const { pruefeAntwort } = useKonfliktMeldung('Krankmeldung');
    const [laeuftId, setLaeuftId] = useState<number | null>(null);

    const sende = async (m: Krankmeldung, aktion: string, erfolg: string, ersatzFehler: string) => {
        setLaeuftId(m.id);
        try {
            const res = await fetch(`/api/langzeitkrankmeldungen/${m.id}/${aktion}?version=${m.version}`, { method: 'POST' });
            // 409 kann auch „Monat ist abgeschlossen“ heißen: den Satz des Servers zeigen.
            if (await pruefeAntwort(res, { serverMeldung: true })) return;
            if (!res.ok) { toast.error(await leseFehlermeldung(res, ersatzFehler)); return; }
            toast.success(erfolg);
            refreshNotifications();
            await nachher(m.id);
        } catch (err) {
            console.error(`${aktion} fehlgeschlagen`, err);
            toast.error(KEINE_VERBINDUNG);
        } finally {
            setLaeuftId(null);
        }
    };

    const gibUrlaubZurueck = async (m: Krankmeldung) => {
        const bestaetigt = await confirm({
            title: 'Liegt das Attest vor?',
            message: `Der Urlaub von ${vornameNachname(m.mitarbeiterName)} in dieser Krankheit wird zu Krankheitstagen. Der Resturlaub steigt wieder.`,
            confirmLabel: 'Urlaub zurückgeben',
            cancelLabel: 'Abbrechen',
            variant: 'info',
            standardFokus: 'abbrechen',
        });
        if (bestaetigt) await sende(m, 'urlaub-zurueckgeben', 'Urlaub zurückgegeben.', 'Der Urlaub konnte nicht zurückgegeben werden.');
    };
    const merkeGespraech = (m: Krankmeldung) =>
        sende(m, 'gespraech-angeboten', 'Gespräch als angeboten gespeichert.', 'Das Gespräch konnte nicht gespeichert werden.');

    return { laeuftId, gibUrlaubZurueck, merkeGespraech };
}
