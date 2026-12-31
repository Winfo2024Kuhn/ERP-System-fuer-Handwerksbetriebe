/** Kennung aus der Adresse (`?dokument=42`); `null` ohne oder mit ungültigem Wert. */
export function idAusAdresse(params: URLSearchParams, name: string): number | null {
    const id = Number(params.get(name));
    return Number.isInteger(id) && id > 0 ? id : null;
}
