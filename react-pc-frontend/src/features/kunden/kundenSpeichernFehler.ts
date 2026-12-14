interface FeldFehler {
    field?: unknown;
    message?: unknown;
}

/**
 * Meldung aus der Fehlerantwort beim Speichern eines Kunden. Prüffehler (`@PastOrPresent` …)
 * stehen in `fields[].message`, das oberste `message` ist dann nur „Die Eingaben sind … ungueltig.“
 * `geburtstag` sagt, ob der Fehler am Geburtstag hängt (der wird als Toast gemeldet).
 */
export function kundenSpeichernFehler(body: unknown): { meldung: string; geburtstag: boolean } {
    const daten = (body && typeof body === 'object' ? body : {}) as { message?: unknown; fields?: unknown };
    const felder: FeldFehler[] = Array.isArray(daten.fields) ? daten.fields : [];
    const feldMeldungen = felder.map(f => f.message).filter((m): m is string => typeof m === 'string' && m.trim() !== '');
    const geburtstag = felder.some(f => f.field === 'geburtstag');
    if (feldMeldungen.length > 0) return { meldung: feldMeldungen.join(' '), geburtstag };
    const meldung = typeof daten.message === 'string' && daten.message.trim() ? daten.message : 'Speichern fehlgeschlagen.';
    return { meldung, geburtstag };
}
