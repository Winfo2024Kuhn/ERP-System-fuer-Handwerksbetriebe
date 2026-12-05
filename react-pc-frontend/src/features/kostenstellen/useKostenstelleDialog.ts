import { useState } from 'react';
import { apiAnfrage, fehlerText } from '../../lib/apiFehler';
import { useToast } from '../../components/ui/toast';
import type { KostenstellenTyp } from './kostenstellenTypen';

/** Was im Dialog „Kostenstelle bearbeiten“ steht. Ohne `id` wird neu angelegt. */
export interface KostenstelleEntwurf {
    id?: number;
    bezeichnung: string;
    typ: KostenstellenTyp;
    beschreibung: string;
    /** Platz in der Reihenfolge; `null` lässt beim Ändern den bisherigen Platz stehen. */
    sortierung: number | null;
}

const SPEICHERN_FEHLER = 'Die Kostenstelle konnte nicht gespeichert werden.';

/** Nur die Felder der Kostenstelle, keine Summen aus der Auswertung. */
export function kostenstellePayload(entwurf: KostenstelleEntwurf) {
    return {
        bezeichnung: entwurf.bezeichnung.trim(),
        typ: entwurf.typ,
        beschreibung: entwurf.beschreibung.trim() || null,
        istFixkosten: entwurf.typ === 'GEMEINKOSTEN',
        istInvestition: entwurf.typ === 'LAGER',
        aktiv: true,
        sortierung: entwurf.sortierung,
    };
}

/**
 * Zustand und Speichern des Dialogs „Neue Kostenstelle“ bzw. „Kostenstelle bearbeiten“,
 * gemeinsam für Übersicht und Detailseite. Während des Speicherns bleibt der Dialog offen und gesperrt.
 */
export function useKostenstelleDialog(onGespeichert: () => void) {
    const toast = useToast();
    const [entwurf, setEntwurf] = useState<KostenstelleEntwurf | null>(null);
    const [speichert, setSpeichert] = useState(false);

    const oeffneNeu = (sortierung: number) => setEntwurf({ bezeichnung: '', typ: 'GEMEINKOSTEN', beschreibung: '', sortierung });
    const oeffneBearbeiten = (ks: { id: number; bezeichnung: string; typ: KostenstellenTyp; beschreibung: string | null }) =>
        setEntwurf({ id: ks.id, bezeichnung: ks.bezeichnung, typ: ks.typ, beschreibung: ks.beschreibung ?? '', sortierung: null });
    const schliessen = () => { if (!speichert) setEntwurf(null); };
    const setze = (teil: Partial<KostenstelleEntwurf>) => setEntwurf(alt => (alt ? { ...alt, ...teil } : alt));

    const speichern = () => {
        if (!entwurf || speichert || !entwurf.bezeichnung.trim()) return;
        const daten = kostenstellePayload(entwurf);
        setSpeichert(true);
        apiAnfrage(
            entwurf.id ? `/api/firma/kostenstellen/${encodeURIComponent(entwurf.id)}` : '/api/firma/kostenstellen',
            { method: entwurf.id ? 'PUT' : 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(daten) },
            SPEICHERN_FEHLER,
        )
            .then(() => {
                setEntwurf(null);
                toast.success(`Kostenstelle „${daten.bezeichnung}“ gespeichert.`);
                onGespeichert();
            })
            .catch((err: unknown) => toast.error(fehlerText(err, SPEICHERN_FEHLER)))
            .finally(() => setSpeichert(false));
    };

    return { entwurf, speichert, oeffneNeu, oeffneBearbeiten, schliessen, setze, speichern };
}

export type KostenstelleDialogStand = ReturnType<typeof useKostenstelleDialog>;
