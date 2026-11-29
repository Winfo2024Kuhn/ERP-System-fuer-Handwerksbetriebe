import type { AktiverMitarbeiter } from '../../features/mitarbeiter/aktiveMitarbeiter';

/**
 * Regeln der Ehegattengehalt-Automatik in den Kassen-Einstellungen. Der Betrag
 * kommt vom Mitarbeiter (fester Monatslohn oder Minijob-Grenze), nie von hier.
 */

/** Meldung vor dem Speichern (gleich wie beim Server) oder `null`. */
export function pruefeEhegattengehalt(e: { aktiv: boolean; mitarbeiterId: number | null; mitarbeiter: AktiverMitarbeiter[] }): string | null {
    if (!e.aktiv) return null;
    if (e.mitarbeiterId == null) return 'Ehegattengehalt: Bitte die Person wählen, die das Gehalt bekommt.';
    const person = e.mitarbeiter.find(m => m.id === e.mitarbeiterId);
    if (person && person.monatslohnAktuell == null) {
        return `Ehegattengehalt: Bei ${person.name} ist kein fester Monatslohn hinterlegt. Bitte unter Mitarbeiter → Lohn eintragen.`;
    }
    return null;
}

/** Auswahl „Wer bekommt das Gehalt?“: aktive Mitarbeiter, eine gespeicherte inaktive Person bleibt sichtbar. */
export function ehegattengehaltOptionen(mitarbeiter: AktiverMitarbeiter[], gespeichert: { id: number | null; name: string | null }) {
    const optionen = [{ value: '', label: '– bitte wählen –' }, ...mitarbeiter.map(m => ({ value: String(m.id), label: m.name }))];
    if (gespeichert.id != null && !mitarbeiter.some(m => m.id === gespeichert.id)) {
        optionen.push({ value: String(gespeichert.id), label: `${gespeichert.name ?? 'Unbekannt'} (nicht mehr aktiv)` });
    }
    return optionen;
}

/** Monatsbetrag der gewählten Person; für die gespeicherte Person ohne Listeneintrag der Betrag des Servers. */
export function ehegattengehaltBetrag(mitarbeiterId: number | null, mitarbeiter: AktiverMitarbeiter[], gespeichert: { mitarbeiterId: number | null; betrag: number | null }): number | null {
    if (mitarbeiterId == null) return null;
    const person = mitarbeiter.find(m => m.id === mitarbeiterId);
    if (person) return person.monatslohnAktuell;
    return mitarbeiterId === gespeichert.mitarbeiterId ? gespeichert.betrag : null;
}
