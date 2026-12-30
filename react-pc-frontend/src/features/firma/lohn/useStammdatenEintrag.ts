import { useState } from 'react';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { useToast } from '../../../components/ui/toast';
import { leseFehlermeldung } from '../../../lib/apiFehler';
import { LOHN_PFAD } from './useLohnStammdaten';

interface Optionen {
    /** Teil der Adresse unter den Lohn-Stammdaten, z. B. „krankenkassen“, oder eine volle Adresse ab „/api/“. */
    pfad: string;
    /** Name in Meldungen, z. B. „Krankenkasse“. */
    name: string;
    neuLaden: () => void;
}

/** Eintrag der Lohn-Stammdaten im Dialog neu anlegen, ändern und löschen. Bei einem Fehler bleibt der Entwurf stehen. */
export function useStammdatenEintrag<E extends { id?: number }>({ pfad, name, neuLaden }: Optionen) {
    const toast = useToast();
    const confirm = useConfirm();
    const [entwurf, setEntwurf] = useState<E | null>(null);
    const [speichert, setSpeichert] = useState(false);

    /** Schickt die Anfrage; `true`, wenn der Server zugestimmt hat. Sonst steht der Grund im Toast. */
    const sende = async (id: number | undefined, init: RequestInit, ersatz: string): Promise<boolean> => {
        const url = `${pfad.startsWith('/') ? pfad : `${LOHN_PFAD}/${pfad}`}${id ? `/${encodeURIComponent(String(id))}` : ''}`;
        try {
            const res = await fetch(url, init);
            if (res.ok) return true;
            toast.error(await leseFehlermeldung(res, ersatz));
        } catch {
            toast.error(ersatz);
        }
        return false;
    };

    const speichern = async (daten: object): Promise<void> => {
        setSpeichert(true);
        const ok = await sende(entwurf?.id, {
            method: entwurf?.id ? 'PUT' : 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(daten),
        }, `${name} konnte nicht gespeichert werden.`);
        setSpeichert(false);
        if (!ok) return;
        setEntwurf(null);
        neuLaden();
        toast.success(`${name} gespeichert.`);
    };

    const loeschen = async (id: number | undefined, frage: { titel: string; text: string }): Promise<void> => {
        if (!id || !(await confirm({ title: frage.titel, message: frage.text, confirmLabel: 'Löschen', variant: 'danger' }))) return;
        if (!(await sende(id, { method: 'DELETE' }, `${name} konnte nicht gelöscht werden.`))) return;
        neuLaden();
        toast.success(`${name} gelöscht.`);
    };

    const aendern = (teil: Partial<E>) => setEntwurf(prev => (prev ? { ...prev, ...teil } : prev));

    return { entwurf, setEntwurf, aendern, speichert, speichern, loeschen };
}
