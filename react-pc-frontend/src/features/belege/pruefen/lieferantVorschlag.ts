/** Reine Regeln: welcher vorhandene Lieferant könnte mit dem gelesenen Namen gemeint sein? */

const RECHTSFORMEN = ['gmbh', 'mbh', 'ag', 'kg', 'ohg', 'ug', 'gbr', 'ek', 'co', 'und', 'inh', 'se', 'eg'];

const woerter = (name: string) => name.toLocaleLowerCase('de-DE').split(/[^a-z0-9äöüß]+/).filter(w => w.length > 1);
const kern = (name: string) => {
    const ohneForm = woerter(name).filter(w => !RECHTSFORMEN.includes(w));
    return ohneForm.length > 0 ? ohneForm : woerter(name);
};

/** Ein Wort für die Suche im Server: das längste, das keine Rechtsform ist. */
export function suchwort(name: string): string {
    const bestes = [...kern(name)].sort((a, b) => b.length - a.length)[0];
    return name.split(/\s+/).find(w => w.toLocaleLowerCase('de-DE').includes(bestes ?? '')) ?? name;
}

/** Der ähnlichste Treffer, wenn mindestens die Hälfte der Wörter übereinstimmt; sonst `null`. */
export function aehnlichster<T extends { lieferantenname: string }>(name: string, treffer: T[]): T | null {
    const gesucht = kern(name);
    if (gesucht.length === 0) return null;
    const bewertet = treffer.map(l => {
        const da = kern(l.lieferantenname);
        const gleich = gesucht.filter(w => da.includes(w)).length;
        return { l, wert: gleich / Math.max(gesucht.length, da.length) };
    }).sort((a, b) => b.wert - a.wert)[0];
    return bewertet && bewertet.wert >= 0.5 ? bewertet.l : null;
}
