/** Reine Regeln für „Aufteilung bearbeiten“: welche Seiten und Zeilen zu welchem Teil der PDF gehören. */
import { pruefeSeiten, seitenAlsText, seitenNummern } from '../../lib/pdfSeiten';
import type { AufteilungAnfrage, Teil, Zeile, Zeugnis } from './zeugnisTypen';

export const MAX_TEILE = 60;
export const MAX_BEZEICHNUNG = 500;
export const MAX_ART = 20;
const MAX_SEITENTEXT = 200;

export interface TeilEntwurf {
    /** Bleibt beim Bearbeiten gleich, auch bei neuen Teilen ohne `id`. */
    schluessel: string;
    id: number | null;
    seiten: string;
    bezeichnung: string;
    art: string;
    zeilen: Zeile[];
}

export interface AufteilungEntwurf {
    version: number;
    teile: TeilEntwurf[];
}

/** Platzhalter sind kein Material: nichts zum Verschieben, der Server legt sie selbst an und löscht sie. */
const nurMaterial = (zeilen: Zeile[]) => zeilen.filter(z => !z.platzhalter);

const alleSeiten = (gesamt: number | null) => (gesamt == null || gesamt <= 1 ? '1' : `1-${gesamt}`);

export function entwurfAus(zeugnis: Zeugnis): AufteilungEntwurf {
    return {
        version: zeugnis.version,
        teile: zeugnis.teile.map((teil: Teil) => ({
            schluessel: `t${teil.id}`, id: teil.id, seiten: teil.seiten ?? alleSeiten(zeugnis.seitenGesamt),
            bezeichnung: teil.bezeichnung, art: teil.art ?? '', zeilen: nurMaterial(teil.zeilen),
        })),
    };
}

export function aendereTeil(entwurf: AufteilungEntwurf, schluessel: string, felder: Partial<Pick<TeilEntwurf, 'seiten' | 'bezeichnung' | 'art'>>): AufteilungEntwurf {
    return { ...entwurf, teile: entwurf.teile.map(t => (t.schluessel === schluessel ? { ...t, ...felder } : t)) };
}

/** Seiten eines Teils einzeln; bei leerem oder ungültigem Text keine. */
export const seitenVon = (teil: TeilEntwurf): number[] => seitenNummern(teil.seiten) ?? [];

/** Klick auf eine Seite: dazu oder wieder weg. Ein Tippfehler im Feld bleibt stehen, statt überschrieben zu werden. */
export function schalteSeite(entwurf: AufteilungEntwurf, schluessel: string, seite: number): AufteilungEntwurf {
    const teil = entwurf.teile.find(t => t.schluessel === schluessel);
    if (!teil) return entwurf;
    const bisher = teil.seiten.trim() ? seitenNummern(teil.seiten) : [];
    if (!bisher) return entwurf;
    return aendereTeil(entwurf, schluessel, {
        seiten: seitenAlsText(bisher.includes(seite) ? bisher.filter(s => s !== seite) : [...bisher, seite]),
    });
}

export function offeneSeitenIn(entwurf: AufteilungEntwurf, gesamt: number | null): number[] {
    const belegt = new Set(entwurf.teile.flatMap(seitenVon));
    return Array.from({ length: gesamt ?? 0 }, (_, i) => i + 1).filter(seite => !belegt.has(seite));
}

/** Warum ein Teil nicht gelöscht werden kann, sonst `null`. */
export function teilLoeschGrund(entwurf: AufteilungEntwurf, teil: TeilEntwurf): string | null {
    if (entwurf.teile.length <= 1) return 'Mindestens ein Teil muss bleiben.';
    return teil.zeilen.length > 0 ? 'Verschieb erst die Zeilen in einen anderen Teil.' : null;
}

export function loescheTeil(entwurf: AufteilungEntwurf, schluessel: string): AufteilungEntwurf {
    return { ...entwurf, teile: entwurf.teile.filter(t => t.schluessel !== schluessel) };
}

export function verschiebeZeile(entwurf: AufteilungEntwurf, zeileId: number, nach: string): AufteilungEntwurf {
    const zeile = entwurf.teile.flatMap(t => t.zeilen).find(z => z.id === zeileId);
    if (!zeile) return entwurf;
    return {
        ...entwurf,
        teile: entwurf.teile.map(t => {
            const ohne = t.zeilen.filter(z => z.id !== zeileId);
            return { ...t, zeilen: t.schluessel === nach ? [...ohne, zeile] : ohne };
        }),
    };
}

/** Neuer Teil am Ende; die Seiten, die noch niemand hat, sind schon eingetragen. */
export function fuegeTeilHinzu(entwurf: AufteilungEntwurf, gesamt: number | null): AufteilungEntwurf {
    const vergeben = new Set(entwurf.teile.map(t => t.schluessel));
    let nr = 1;
    while (vergeben.has(`neu${nr}`)) nr++;
    const neu: TeilEntwurf = { schluessel: `neu${nr}`, id: null, seiten: seitenAlsText(offeneSeitenIn(entwurf, gesamt)), bezeichnung: '', art: '', zeilen: [] };
    return { ...entwurf, teile: [...entwurf.teile, neu] };
}

/** Fehler im Feld „Seiten“, sonst `null`. */
export function seitenFehler(teil: TeilEntwurf, gesamt: number | null): string | null {
    if (!teil.seiten.trim()) return 'Bitte die Seiten angeben.';
    if (teil.seiten.trim().length > MAX_SEITENTEXT) return `Die Seitenangabe ist zu lang (höchstens ${MAX_SEITENTEXT} Zeichen).`;
    const pruefung = pruefeSeiten(teil.seiten, gesamt, MAX_SEITENTEXT);
    return pruefung.ok ? null : pruefung.meldung;
}

/** Warum „Speichern“ noch gesperrt ist, sonst `null`. */
export function entwurfSperrgrund(entwurf: AufteilungEntwurf, gesamt: number | null): string | null {
    for (const [i, teil] of entwurf.teile.entries()) {
        const fehler = seitenFehler(teil, gesamt) ?? (teil.bezeichnung.trim() ? null : 'Bitte eine Bezeichnung angeben.');
        if (fehler) return `Teil ${i + 1}: ${fehler}`;
    }
    return null;
}

export function zuAnfrage(entwurf: AufteilungEntwurf): AufteilungAnfrage {
    return {
        version: entwurf.version,
        teile: entwurf.teile.map(t => ({
            id: t.id, seiten: t.seiten.trim(), bezeichnung: t.bezeichnung.trim(), art: t.art.trim() || null, zeilenIds: t.zeilen.map(z => z.id),
        })),
    };
}

/** Ginge beim Schließen etwas verloren? Die Reihenfolge der Zeilen in einem Teil zählt nicht. */
export function istGeaendert(entwurf: AufteilungEntwurf, zeugnis: Zeugnis): boolean {
    const vergleichbar = (e: AufteilungEntwurf) => JSON.stringify(zuAnfrage(e).teile.map(t => ({ ...t, zeilenIds: [...t.zeilenIds].sort((a, b) => a - b) })));
    return vergleichbar(entwurf) !== vergleichbar(entwurfAus(zeugnis));
}

/**
 * Jemand hat inzwischen gespeichert: Die eigenen Eingaben bleiben, passen aber wieder zum neuen Stand.
 * Verschwundene Teile gelten als neu, verschwundene Zeilen fallen weg, neue Zeilen kommen in den ersten Teil.
 */
export function passeEntwurfAn(entwurf: AufteilungEntwurf, neu: Zeugnis): AufteilungEntwurf {
    const teilIds = new Set(neu.teile.map(t => t.id));
    const neueZeilen = new Map(neu.teile.flatMap(t => nurMaterial(t.zeilen)).map(z => [z.id, z]));
    const teile = entwurf.teile.map(t => ({
        ...t,
        id: t.id != null && teilIds.has(t.id) ? t.id : null,
        zeilen: t.zeilen.flatMap(z => neueZeilen.get(z.id) ?? []),
    }));
    const verteilt = new Set(teile.flatMap(t => t.zeilen).map(z => z.id));
    const uebrig = [...neueZeilen.values()].filter(z => !verteilt.has(z.id));
    return { version: neu.version, teile: teile.map((t, i) => (i === 0 ? { ...t, zeilen: [...t.zeilen, ...uebrig] } : t)) };
}
