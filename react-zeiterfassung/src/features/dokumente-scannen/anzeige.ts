/** Datum ohne Zeitzonen-Verschiebung: `2026-12-01` ist überall der 01.12.2026. */
export function datumText(datum: string): string {
    const [jahr, monat, tag] = datum.slice(0, 10).split('-')
    return `${tag}.${monat}.${jahr}`
}

const EURO = new Intl.NumberFormat('de-DE', { style: 'currency', currency: 'EUR' })
export const betragText = (betrag: number): string => EURO.format(betrag)
