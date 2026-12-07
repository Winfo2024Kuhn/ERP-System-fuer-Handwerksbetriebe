/**
 * Verlinkter Anruf bzw. verlinkte Nachricht in der Adresse (`?anruf=90`, `?nachricht=11`): in der Anrufliste und im Reiter „Anrufe“
 * der Kunden- bzw. Lieferantenakte (`/kunden?kundeId=7&anruf=90`, `/lieferanten?lieferantId=3&anruf=90`).
 */

function idAusAdresse(params: URLSearchParams, name: string): number | null {
    const id = Number(params.get(name));
    return Number.isInteger(id) && id > 0 ? id : null;
}

/** ID des hervorgehobenen Anrufs; `null` ohne oder mit ungültigem Wert. */
export function anrufAusAdresse(params: URLSearchParams): number | null {
    return idAusAdresse(params, 'anruf');
}

/** ID der hervorgehobenen Nachricht (`?nachricht=11`, Anrufbeantworter), gleiche Regel. */
export function nachrichtAusAdresse(params: URLSearchParams): number | null {
    return idAusAdresse(params, 'nachricht');
}

/** Kopie der Adressparameter ohne Hervorhebung, alles andere bleibt. */
export function ohneAnruf(params: URLSearchParams): URLSearchParams {
    const naechste = new URLSearchParams(params);
    naechste.delete('anruf');
    return naechste;
}
