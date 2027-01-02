import type { Locator } from '@playwright/test';
import { expect } from './test';

/**
 * Handy: Alles Antippbare im Bereich ist mindestens 44 px hoch. Der InfoButton (eigene, groessere
 * Tippzone um das Symbol) und Knoepfe in Tabellenzeilen (dort ist die ganze Zeile antippbar) sind ausgenommen.
 * Bei einem Haken zaehlt seine Beschriftung mit, sie schaltet ihn um.
 */
export async function tippflaechenGrossGenug(bereich: Locator): Promise<void> {
    const zuKlein = await bereich.evaluate((wurzel) => Array.from(wurzel.querySelectorAll<HTMLElement>('button, input:not([type=file]):not([type=radio]), textarea, [role=tab]'))
        .filter((el) => el.offsetParent !== null && !el.getAttribute('aria-label')?.startsWith('Mehr zu:') && !el.closest('nav, tr'))
        .map((el) => ({ name: el.getAttribute('aria-label') ?? el.textContent?.trim() ?? '', hoehe: Math.round((el.matches('[type=checkbox]') ? el.closest('label') ?? el : el).getBoundingClientRect().height) }))
        .filter((e) => e.hoehe > 1 && e.hoehe < 44));
    expect(zuKlein, 'Tippflaechen unter 44 px').toEqual([]);
    await infoTippzoneFrei(bereich);
}

/** Die unsichtbar vergroesserte Tippzone eines InfoButtons darf keinem Nachbarn (Feld, Knopf, Link) den Tipp wegnehmen. */
async function infoTippzoneFrei(bereich: Locator): Promise<void> {
    const verdeckt = await bereich.evaluate((wurzel) => Array.from(wurzel.querySelectorAll<HTMLElement>('button[aria-label^="Mehr zu:"]')).flatMap((info) => {
        if (info.offsetParent === null) return [];
        info.scrollIntoView({ block: 'center' });
        const i = info.getBoundingClientRect();
        return Array.from(wurzel.querySelectorAll<HTMLElement>('button, a[href], input, textarea, [role=radio], [role=tab]')).filter((nachbar) => {
            const n = nachbar.getBoundingClientRect();
            if (nachbar === info || nachbar.offsetParent === null || n.bottom < i.top - 24 || n.top > i.bottom + 24) return false;
            // Raster ueber den Nachbarn, 1 px innerhalb seiner Kante: Wem gehoert der Tipp dort?
            const xs = [i.left - 8, i.left + 4, i.left + 12, i.right - 4, i.right + 8, n.left + 1, n.right - 2].filter((x) => x > n.left && x < n.right);
            const ys = [n.top + 1, n.bottom - 2, (n.top + n.bottom) / 2];
            return xs.some((x) => ys.some((y) => document.elementFromPoint(x, y)?.closest('button') === info));
        }).map((nachbar) => `${info.getAttribute('aria-label')} nimmt "${nachbar.getAttribute('aria-label') ?? nachbar.textContent?.trim().slice(0, 40)}" den Tipp weg`);
    }));
    expect(verdeckt, 'Tippzone des InfoButtons ueberdeckt Nachbarn').toEqual([]);
}
