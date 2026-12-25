/** Reine Regeln für die Liste „Fehlende Lohnabrechnungen“ der Erfolgsanalyse. */
import { monatsName } from '../../lib/datum';
import type { FehlendeLohnabrechnung } from './erfolgsanalyseTypen';

export const SICHTBAR_ANFANGS = 5;

export const kopfText = (anzahl: number) => (anzahl === 1
    ? 'Es fehlt 1 Lohnabrechnung. „Bleibt übrig“ ist dadurch zu hoch.'
    : `Es fehlen ${anzahl} Lohnabrechnungen. „Bleibt übrig“ ist dadurch zu hoch.`);

export const keineImJahrText = (jahr: number) =>
    `Für ${jahr} sind keine Lohnabrechnungen hinterlegt. Die Löhne fehlen in den Ausgaben, „Bleibt übrig“ ist dadurch zu hoch.`;

const zeitraum = (e: FehlendeLohnabrechnung) => `${monatsName(e.monat)} ${e.jahr}`;

export const zeilenText = (e: FehlendeLohnabrechnung) => `${zeitraum(e)} · ${e.mitarbeiterName}`;

export const keinLohnText = (e: FehlendeLohnabrechnung) =>
    `Für ${e.mitarbeiterName} wird im ${zeitraum(e)} kein Lohn erwartet.`;

export const nachtragenLabel = (e: FehlendeLohnabrechnung) => `Lohn für ${e.mitarbeiterName}, ${zeitraum(e)} nachtragen`;

export const keinLohnLabel = (e: FehlendeLohnabrechnung) => `Für ${e.mitarbeiterName} im ${zeitraum(e)} keinen Lohn erwarten`;

export const eintragSchluessel = (e: FehlendeLohnabrechnung) => `${e.mitarbeiterId}-${e.jahr}-${e.monat}`;

/** Ohne ausgeblendete Einträge; zugeklappt nur die ersten {@link SICHTBAR_ANFANGS}. */
export function sichtbareEintraege(liste: FehlendeLohnabrechnung[], ausgeblendet: ReadonlySet<string>, alleZeigen: boolean) {
    const offen = liste.filter(e => !ausgeblendet.has(eintragSchluessel(e)));
    const gekuerzt = !alleZeigen && offen.length > SICHTBAR_ANFANGS;
    return { zeilen: gekuerzt ? offen.slice(0, SICHTBAR_ANFANGS) : offen, anzahl: offen.length, gekuerzt };
}

/** Aufeinanderfolgende Einträge desselben Monats als Gruppe; die Reihenfolge kommt vom Server. */
export function nachMonatGruppiert(liste: FehlendeLohnabrechnung[]): { titel: string; eintraege: FehlendeLohnabrechnung[] }[] {
    const gruppen: { titel: string; eintraege: FehlendeLohnabrechnung[] }[] = [];
    for (const e of liste) {
        const titel = zeitraum(e);
        const letzte = gruppen.at(-1);
        if (letzte?.titel === titel) letzte.eintraege.push(e);
        else gruppen.push({ titel, eintraege: [e] });
    }
    return gruppen;
}
