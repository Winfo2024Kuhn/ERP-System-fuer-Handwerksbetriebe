import type { DocBlock } from './types';

/** „1 Leistung“ bzw. „3 Leistungen“. */
export const mehrzahl = (n: number, einzahl: string, mehr: string): string => `${n} ${n === 1 ? einzahl : mehr}`;

/** Zusammenfassung im zugeklappten Bauabschnitt, z. B. „3 Leistungen, 1 Textbaustein“. */
export function inhaltKurz(children: readonly DocBlock[]): string {
    const leistungen = children.filter(c => c.type === 'SERVICE').length;
    const texte = children.filter(c => c.type === 'TEXT').length;
    const teile = [
        leistungen > 0 || texte === 0 ? mehrzahl(leistungen, 'Leistung', 'Leistungen') : null,
        texte > 0 ? mehrzahl(texte, 'Textbaustein', 'Textbausteine') : null,
    ];
    return teile.filter(Boolean).join(', ');
}
