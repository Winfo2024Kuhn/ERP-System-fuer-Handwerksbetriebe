/**
 * Gemeinsame Datumsumwandlung fuer das PC-Frontend.
 *
 * Nicht durch `toISOString()` ersetzen: das rechnet nach UTC um. In
 * Deutschland (UTC+1/+2) wird aus dem 1. Januar 00:00 Ortszeit der
 * 31. Dezember des Vorjahres — Stichtage, Filter und Belegdaten
 * griffen dann einen Tag daneben.
 */
export function isoDatum(datum: Date): string {
    const zweistellig = (n: number) => String(n).padStart(2, '0');
    return `${datum.getFullYear()}-${zweistellig(datum.getMonth() + 1)}-${zweistellig(datum.getDate())}`;
}

/**
 * Heutiges Datum als `YYYY-MM-DD` in lokaler Zeit.
 *
 * Bewusst eine Funktion und keine Modulkonstante: die Anwendung bleibt
 * oft ueber Mitternacht hinaus geoeffnet, ein beim Laden eingefrorener
 * Wert waere dann falsch.
 */
export function heuteIso(): string {
    return isoDatum(new Date());
}

/** Laufendes Jahr in lokaler Zeit; wie `heuteIso()` bei jedem Aufruf neu. */
export function aktuellesJahr(): number {
    return new Date().getFullYear();
}

/** `2026-03-10` → Date, oder null wenn das Datum nicht real existiert (31.02.). */
export function parseIsoDatum(value: string): Date | null {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return null;
    const [jahr, monat, tag] = value.split('-').map(Number);
    const datum = new Date(0); datum.setFullYear(jahr, monat - 1, tag); datum.setHours(0, 0, 0, 0);
    return isoDatum(datum) === value ? datum : null;
}

/** ISO-Datum plus Tage (negativ = zurück), z. B. Rechnungsdatum + Zahlungsziel; `null` ohne gültiges Datum. */
export function plusTage(datum: string, tage: number): string | null {
    const start = parseIsoDatum(datum);
    if (!start) return null;
    start.setDate(start.getDate() + tage);
    return isoDatum(start);
}

/** Tage von heute bis zu einem ISO-Datum (0 = heute, negativ = vorbei); `null` ohne gültiges Datum. */
export function tageBis(datum: string | null | undefined): number | null {
    const ziel = parseIsoDatum((datum ?? '').slice(0, 10));
    const heute = parseIsoDatum(heuteIso());
    // Runden gleicht die Stunde der Zeitumstellung aus.
    return ziel && heute ? Math.round((ziel.getTime() - heute.getTime()) / 86_400_000) : null;
}

/**
 * Wandelt eine deutsche Eingabe in ein ISO-Datum. Akzeptiert `9.9.1967`,
 * `09.09.1967` und `09091967`; zweistellige Jahre werden bewusst NICHT
 * geraten, weil bei Geburtsdaten 67 sowohl 1967 als auch 2067 sein kann.
 */
export function parseDeutschesDatum(entwurf: string): string | null {
    const treffer = /^(\d{1,2})[.\-/ ]?(\d{1,2})[.\-/ ]?(\d{4})$/.exec(entwurf.trim());
    if (!treffer) return null;
    const [, tag, monat, jahr] = treffer;
    const iso = `${jahr}-${monat.padStart(2, '0')}-${tag.padStart(2, '0')}`;
    return parseIsoDatum(iso) ? iso : null;
}

/** ISO-Datum oder -Zeitpunkt (`2026-03-02`, `2026-03-02T10:00:00`) als „02.03.2026“; leer bei fehlendem oder kaputtem Wert. */
export function formatDatum(iso: string | null | undefined): string {
    const treffer = /^(\d{4})-(\d{2})-(\d{2})/.exec(iso ?? '');
    return treffer ? `${treffer[3]}.${treffer[2]}.${treffer[1]}` : '';
}

/** Zeitpunkt (`2026-12-01T10:15:00`) als „01.12.2026, 10:15 Uhr“; ohne Uhrzeit nur das Datum, leer bei kaputtem Wert. */
export function formatDatumUhrzeit(iso: string | null | undefined): string {
    const datum = formatDatum(iso);
    const zeit = /T(\d{2}):(\d{2})/.exec(iso ?? '');
    return datum && zeit ? `${datum}, ${zeit[1]}:${zeit[2]} Uhr` : datum;
}

/** Zeitpunkt mit Zeitzone (`2026-12-28T18:35:00Z`) als Uhrzeit in Ortszeit, z. B. „19:35“; leer bei kaputtem Wert. */
export function formatUhrzeit(iso: string | null | undefined): string {
    const zeit = new Date(iso ?? '');
    return Number.isNaN(zeit.getTime()) ? '' : zeit.toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' });
}

export const MONATSNAMEN = [
    'Januar', 'Februar', 'März', 'April', 'Mai', 'Juni',
    'Juli', 'August', 'September', 'Oktober', 'November', 'Dezember',
] as const;

/** Deutscher Monatsname zu 1–12, sonst „Monat 13“. */
export function monatsName(monat: number): string {
    return MONATSNAMEN[monat - 1] ?? `Monat ${monat}`;
}
