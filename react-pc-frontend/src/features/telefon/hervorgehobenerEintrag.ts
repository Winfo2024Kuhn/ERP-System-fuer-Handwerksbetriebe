/**
 * Reine Regeln für den hervorgehobenen Eintrag einer Telefon-Liste (Link aus der Glocke,
 * `?anruf=` bzw. `?nachricht=`), wenn er nicht auf der geladenen ersten Seite steht.
 */

interface ListenStand<T> {
    eintraege: readonly T[];
    laedt: boolean;
    fehler: string | null;
}

/** Einzeln nachladen, wenn die Liste fertig geladen ist und der hervorgehobene Eintrag darin fehlt. */
export function brauchtEinzelabruf<T extends { id: number }>(id: number | null, liste: ListenStand<T>): boolean {
    if (id === null || liste.laedt || liste.fehler) return false;
    return !liste.eintraege.some((eintrag) => eintrag.id === id);
}

/**
 * Den nachgeladenen Eintrag an den Anfang stellen. Kommt er später über „Mehr laden“
 * in die Liste, bleibt er oben und erscheint nicht ein zweites Mal.
 */
export function mitHervorgehobenemOben<T extends { id: number }>(eintraege: T[], oben: T | null): T[] {
    if (!oben) return eintraege;
    return [oben, ...eintraege.filter((eintrag) => eintrag.id !== oben.id)];
}
