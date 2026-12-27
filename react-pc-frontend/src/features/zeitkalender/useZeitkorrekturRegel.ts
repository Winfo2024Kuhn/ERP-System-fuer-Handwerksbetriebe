import { useToast } from '../../components/ui/toast';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { apiJson } from '../../lib/apiFehler';
import type { RegelStand, ZeitkorrekturRegel } from './tagSperre';

const FEHLER = 'Es konnte nicht geprüft werden, ob du Zeiten ändern darfst. Bitte neu laden.';

async function ladeRegel(signal: AbortSignal): Promise<ZeitkorrekturRegel> {
    const daten = await apiJson<Partial<ZeitkorrekturRegel> | null>('/api/zeitverwaltung/zeitkorrektur-regel', { signal }, FEHLER);
    if (typeof daten?.heute !== 'string' || typeof daten.nurHeute !== 'boolean') throw new Error(FEHLER);
    return { heute: daten.heute, nurHeute: daten.nurHeute };
}

/**
 * Darf der Benutzer auch andere Tage als heute ändern? Lädt mit jedem Kalenderwechsel neu
 * (`schluessel`), damit „heute“ auch stimmt, wenn die Seite über Mitternacht offen war.
 * Admins dürfen immer, für sie wird nichts abgefragt.
 */
export function useZeitkorrekturRegel(istAdmin: boolean, schluessel: string | null): RegelStand & { neuLaden: () => void } {
    const toast = useToast();
    const abfrage = istAdmin ? null : schluessel;
    const { daten, laedt, fehler, neuLaden } = useGeladeneDaten(abfrage, ladeRegel, toast.error, FEHLER);
    return { istAdmin, regel: daten, laedt, fehler: fehler !== null, neuLaden: () => { if (abfrage !== null) neuLaden(); } };
}
