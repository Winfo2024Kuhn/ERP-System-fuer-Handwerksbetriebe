import type { AnfrageZugang } from './zugangApi';

export const KEINE_ADRESSE = 'In der Anfrage steht keine E-Mail-Adresse.';

export const hatFreienZugang = (zugang: AnfrageZugang): boolean => zugang.zugaenge.some(z => z.frei);

/** Warum gerade nicht freigegeben werden kann, als Satz für den Nutzer; `null` = es geht. */
export function sperrgrund(zugang: AnfrageZugang): string | null {
    if (zugang.stoerung) return zugang.stoerung;
    return zugang.zugaenge.length === 0 ? KEINE_ADRESSE : null;
}

/** Gibt es unten im Kopf etwas zu zeigen: einen freien Zugang oder einen Grund? */
export const zeigtStand = (zugang: AnfrageZugang): boolean => hatFreienZugang(zugang) || sperrgrund(zugang) !== null;

/** Frühester Zeitpunkt, zu dem noch eine Mail rausgeht; `null` = keine wartet. */
export function naechsteMail(zugang: AnfrageZugang | null): string | null {
    const zeiten = (zugang?.zugaenge ?? []).flatMap(z => z.mailGeplantUm ?? []);
    return zeiten.length === 0 ? null : zeiten.reduce((a, b) => (Date.parse(b) < Date.parse(a) ? b : a));
}

/** Wartet eine Mail aus `vorher` jetzt nicht mehr? Dann ist sie raus, oder der letzte Versuch steht als Notiz im Tagebuch. */
export const mailErledigt = (vorher: AnfrageZugang | null, jetzt: AnfrageZugang): boolean =>
    (vorher?.zugaenge ?? []).some(alt => alt.mailGeplantUm && !jetzt.zugaenge.find(z => z.email === alt.email)?.mailGeplantUm);

/**
 * Stand nach stillem Neuladen. Meldet die Antwort nur eine Störung (dann gelten alle Adressen als nicht frei),
 * bleibt der bekannte Stand stehen; die wartenden Mails kennt das Programm auch dann.
 */
export function stillUebernehmen(bisher: AnfrageZugang | null, antwort: AnfrageZugang): AnfrageZugang {
    if (!antwort.stoerung || !bisher || bisher.stoerung) return antwort;
    return {
        ...bisher,
        zugaenge: bisher.zugaenge.map(alt => {
            const neu = antwort.zugaenge.find(z => z.email === alt.email);
            return neu ? { ...alt, mailGeplantUm: neu.mailGeplantUm } : alt;
        }),
    };
}
