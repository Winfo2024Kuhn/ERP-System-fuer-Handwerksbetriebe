import { monatsName } from '../../lib/datum';

/** Monate der Kasse stehen überall als „JJJJ-MM“, auch in der Adresse. */
export type Monat = string;

export const istMonat = (wert: string | null | undefined): wert is Monat => /^\d{4}-(0[1-9]|1[0-2])$/.test(wert ?? '');

export const monatAus = (wert: string | null | undefined, heute: string): Monat => (istMonat(wert) ? wert : heute.slice(0, 7));

const teile = (monat: Monat) => monat.split('-').map(Number) as [number, number];

export const monatVon = (jahr: number, monat: number): Monat => `${jahr}-${String(monat).padStart(2, '0')}`;

export function verschiebeMonat(monat: Monat, um: 1 | -1): Monat {
    const [jahr, nummer] = teile(monat);
    const neu = nummer + um;
    if (neu < 1) return monatVon(jahr - 1, 12);
    return neu > 12 ? monatVon(jahr + 1, 1) : monatVon(jahr, neu);
}

export function monatsGrenzen(monat: Monat): { von: string; bis: string } {
    const [jahr, nummer] = teile(monat);
    return { von: `${monat}-01`, bis: `${monat}-${String(new Date(jahr, nummer, 0).getDate()).padStart(2, '0')}` };
}

export function monatsText(monat: Monat): string {
    const [jahr, nummer] = teile(monat);
    return `${monatsName(nummer)} ${jahr}`;
}

/** Nur der Name, z. B. „Dezember“. */
export const monatsWort = (monat: Monat): string => monatsName(teile(monat)[1]);
