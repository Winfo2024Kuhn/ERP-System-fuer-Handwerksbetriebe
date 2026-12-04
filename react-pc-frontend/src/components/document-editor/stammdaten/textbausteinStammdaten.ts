import { findePlatzhalter, verwendeteKuerzel } from '../../textbaustein/platzhalter';
import { NAME_MAX_LAENGE } from '../../textbaustein/textbausteinEntwurf';
import type { Platzhalter, TextbausteinEntwurf } from '../../textbaustein/typen';
import type { TextbausteinApiDto } from '../types';
import type { StammdatenModus } from './StammdatenSpeicherWahl';

/** Vergleich wie beim Katalog: ohne Klammern und Leerraum, Großschreibung egal. */
const schluessel = (kuerzel: string) => kuerzel.replace(/[{}\s]/g, '').toUpperCase();

/**
 * Platzhalter, die im gespeicherten Textbaustein standen, im Dokumenttext aber
 * nicht mehr: Beim Einfügen hat der Editor sie durch echte Werte ersetzt.
 * Liefert die Namen aus dem Katalog (unbekannte als Kürzel), jeden einmal.
 */
export function fehlendePlatzhalter(
    originalHtml: string | null | undefined,
    dokumentHtml: string | null | undefined,
    katalog: readonly Platzhalter[],
): string[] {
    if (!originalHtml) return [];
    const nochDa = new Set(verwendeteKuerzel(dokumentHtml).map(schluessel));
    const namen = verwendeteKuerzel(originalHtml)
        .filter((kuerzel) => !nochDa.has(schluessel(kuerzel)))
        .map((kuerzel) => findePlatzhalter(katalog, kuerzel)?.label ?? kuerzel);
    return [...new Set(namen)];
}

/**
 * Entwurf für den Bearbeiten-Dialog aus dem Dokumenteditor.
 * „ändern“ behält alles vom Original außer dem Text; „neu“ schlägt
 * „Name (Kopie)“ und die Dokumentart des offenen Dokuments vor.
 */
export function entwurfFuerStammdaten(
    modus: StammdatenModus,
    quelle: { html: string; original?: TextbausteinApiDto; dokumentart: string },
): TextbausteinEntwurf {
    const { html, original, dokumentart } = quelle;
    if (modus === 'aendern' && original) {
        return {
            id: original.id,
            name: original.name,
            html,
            dokumenttypen: [...(original.dokumenttypen ?? [])],
            typ: original.typ,
            beschreibung: original.beschreibung ?? null,
            sortOrder: original.sortOrder ?? null,
        };
    }
    return {
        id: null,
        name: original ? `${original.name} (Kopie)`.slice(0, NAME_MAX_LAENGE) : '',
        html,
        dokumenttypen: dokumentart ? [dokumentart] : [],
        typ: original?.typ ?? 'FREITEXT',
        beschreibung: original?.beschreibung ?? null,
        sortOrder: null,
    };
}
