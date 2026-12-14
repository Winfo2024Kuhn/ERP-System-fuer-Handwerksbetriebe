import type { SearchableSelectOption } from '../../components/ui/searchable-select';

/**
 * Suchen für die Verknüpfungen im Termin-Dialog (Projekt, Kunde, Lieferant,
 * Anfrage). Der Server sucht und begrenzt; die erste Option leert die Auswahl.
 * Fehler ergeben eine leere Liste, die Auswahl zeigt dann „keine Treffer“.
 */

async function suche<T>(url: string, liste: (daten: unknown) => T[], leer: string, option: (eintrag: T) => SearchableSelectOption): Promise<SearchableSelectOption[]> {
    try {
        const res = await fetch(url);
        if (!res.ok) return [];
        const daten: unknown = await res.json();
        return [{ value: '', label: leer }, ...liste(daten).map(option)];
    } catch {
        return [];
    }
}

const feld = <T>(name: string) => (daten: unknown): T[] => {
    if (Array.isArray(daten)) return daten as T[];
    const wert = (daten as Record<string, unknown> | null)?.[name];
    return Array.isArray(wert) ? (wert as T[]) : [];
};

const verbunden = (...teile: (string | undefined | null)[]) => teile.filter(Boolean).join(' • ') || undefined;

export const sucheProjekte = (begriff: string) =>
    suche<{ id: number; bauvorhaben: string; auftragsnummer: string; kunde?: string }>(
        `/api/projekte/simple?q=${encodeURIComponent(begriff)}&size=20&nurOffene=false`, feld('projekte'), 'Kein Projekt',
        p => ({ value: String(p.id), label: p.bauvorhaben || `Projekt ${p.id}`, sublabel: verbunden(p.auftragsnummer, p.kunde) }),
    );

export const sucheKunden = (begriff: string) =>
    suche<{ id: number; name: string; kundennummer?: string; ort?: string }>(
        `/api/kunden?q=${encodeURIComponent(begriff)}&size=20`, feld('kunden'), 'Kein Kunde',
        k => ({ value: String(k.id), label: k.name, sublabel: verbunden(k.kundennummer, k.ort) }),
    );

export const sucheLieferanten = (begriff: string) =>
    suche<{ id: number; lieferantenname: string }>(
        `/api/lieferanten?q=${encodeURIComponent(begriff)}&size=20`, feld('lieferanten'), 'Kein Lieferant',
        l => ({ value: String(l.id), label: l.lieferantenname }),
    );

export const sucheAnfragen = (begriff: string) =>
    suche<{ id: number; bauvorhaben: string; kundenName?: string; projektOrt?: string }>(
        `/api/anfragen?q=${encodeURIComponent(begriff)}`, feld('anfragen'), 'Keine Anfrage',
        a => ({ value: String(a.id), label: a.bauvorhaben || `Anfrage ${a.id}`, sublabel: verbunden(a.kundenName, a.projektOrt) }),
    );
