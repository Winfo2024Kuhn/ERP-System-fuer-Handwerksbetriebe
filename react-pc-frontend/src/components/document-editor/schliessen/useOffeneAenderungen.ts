import type { AusgangsGeschaeftsDokument } from '../../../types';
import { useToast } from '../../ui/toast';
import { aenderungsLage, type AenderungsLage } from './offeneAenderungen';

const NICHT_SPEICHERBAR = 'Deine letzten Änderungen sind nicht gespeichert, weil du das Dokument gerade nicht bearbeitest. '
    + 'Klick oben auf „Bearbeiten“ und versuch es noch einmal.';

/** `dokument`: der gerade gespeicherte Stand; null, wenn es nichts zu speichern gab. */
export type SicherErgebnis = { ok: true; dokument: AusgangsGeschaeftsDokument | null } | { ok: false };

/** Speichert offene Änderungen. Bei `ok: false` ist der Grund schon gemeldet. `immer`: auch ohne Änderung. */
export type Sichern = (immer?: boolean) => Promise<SicherErgebnis>;

interface Optionen {
    geaendert: boolean;
    festgeschrieben: boolean;
    nurLesen: boolean;
    /** null bei Fehler, die Meldung zeigt es selbst. */
    speichern: () => Promise<AusgangsGeschaeftsDokument | null>;
    /** Übernimmt eine offene Eingabe; `null`, wenn sich nichts ändert. */
    vorher?: () => Promise<void> | null;
}

/**
 * Lage der offenen Änderungen und `sichern()` für alles, was den gespeicherten
 * Stand braucht (Versand, Buchen, Umsatzsteuer umstellen).
 */
export function useOffeneAenderungen({ geaendert, festgeschrieben, nurLesen, speichern, vorher }: Optionen): { lage: AenderungsLage; sichern: Sichern } {
    const toast = useToast();
    const lage = aenderungsLage({ geaendert, festgeschrieben, nurLesen });

    const sichern: Sichern = async (immer = false) => {
        if (lage === 'nichtSpeicherbar') {
            toast.error(NICHT_SPEICHERBAR);
            return { ok: false };
        }
        const offen = vorher?.() ?? null;
        if (offen) await offen;
        if (lage === 'gespeichert' && ((!immer && !offen) || festgeschrieben || nurLesen)) return { ok: true, dokument: null };
        const dokument = await speichern();
        return dokument ? { ok: true, dokument } : { ok: false };
    };

    return { lage, sichern };
}
