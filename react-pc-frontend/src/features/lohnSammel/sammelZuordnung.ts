/**
 * Reine Regeln für „Sammel-PDF zuordnen“: Zeilen aus dem KI-Vorschlag und die Prüfung vor dem Speichern,
 * mit denselben Meldungen wie der Server.
 */
import { monatsName } from '../../lib/datum';
import { bruttolohnEntwurf, pruefeBruttolohn, type MonatJahr } from '../mitarbeiter/lohnNachtragen';
import { pruefeSeiten, seitenNummern } from '../mitarbeiter/lohnSeiten';
import type { SammelVorschlag, SammelZuordnung } from './sammelApi';

/** Eine Zeile der Zuordnungsliste, Werte wie im Formular (Text). */
export interface SammelZeile {
    schluessel: number;
    mitarbeiterId: string;
    /** Name, wie er in der PDF steht (von der KI); `null` bei selbst hinzugefügten Zeilen. */
    gefundenerName: string | null;
    seiten: string;
    bruttolohn: string;
    schonVorhanden: boolean;
    /** Werte stammen von der KI und wurden noch nicht geändert. */
    ausKi: boolean;
}

export const leereZeile = (schluessel: number): SammelZeile => ({
    schluessel, mitarbeiterId: '', gefundenerName: null, seiten: '', bruttolohn: '', schonVorhanden: false, ausKi: false,
});

export function zeilenAusVorschlag(v: SammelVorschlag, abSchluessel: number): SammelZeile[] {
    return v.zuordnungen.map((z, i) => ({
        schluessel: abSchluessel + i,
        mitarbeiterId: z.mitarbeiterId != null ? String(z.mitarbeiterId) : '',
        gefundenerName: z.gefundenerName,
        seiten: z.seiten ?? '',
        bruttolohn: bruttolohnEntwurf(z.bruttolohn),
        schonVorhanden: z.schonVorhanden,
        ausKi: true,
    }));
}

interface Regeln {
    seitenGesamt: number | null;
    /** Name des Mitarbeiters zur ID (leer, wenn unbekannt). */
    name: (mitarbeiterId: string) => string;
    /** Gilt „schon vorhanden“ noch? Nach einem Monatswechsel nicht mehr. */
    vorhandenGilt: boolean;
}

export interface ZeilenPruefung {
    /** Widerspruch, der an der Zeile steht (Format, doppelt, Seite vergeben). */
    fehler: string | null;
    /** Was noch fehlt; nur als Grund am gesperrten Knopf. */
    fehlt: string | null;
    uebersprungen: boolean;
}

export interface SammelPruefung {
    zeilen: Record<number, ZeilenPruefung>;
    speicherbar: SammelZuordnung[];
    /** Warum „Speichern“ gesperrt ist, sonst `null`. */
    grund: string | null;
}

/** Prüft alle Zeilen; übersprungene (schon vorhanden) zählen nicht mit. */
export function pruefeSammel(zeilen: readonly SammelZeile[], r: Regeln): SammelPruefung {
    const ergebnis: Record<number, ZeilenPruefung> = {};
    const speicherbar: SammelZuordnung[] = [];
    const vergebeneMitarbeiter = new Set<string>();
    const vergebeneSeiten = new Set<number>();

    for (const z of zeilen) {
        const p: ZeilenPruefung = { fehler: null, fehlt: null, uebersprungen: r.vorhandenGilt && z.schonVorhanden };
        ergebnis[z.schluessel] = p;
        if (p.uebersprungen) continue;
        const name = r.name(z.mitarbeiterId) || z.gefundenerName || 'diese Zeile';
        const seiten = z.seiten.trim() ? pruefeSeiten(z.seiten, r.seitenGesamt) : null;
        const brutto = z.bruttolohn.trim() ? pruefeBruttolohn(z.bruttolohn) : null;

        if (!z.mitarbeiterId) p.fehlt = `Bitte für ${name} einen Mitarbeiter wählen.`;
        else if (!seiten) p.fehlt = `Bitte für ${name} die Seiten angeben.`;
        else if (!brutto) p.fehlt = `Bitte für ${name} den Bruttolohn eintragen.`;

        if (seiten && !seiten.ok) p.fehler = seiten.meldung;
        else if (brutto && !brutto.ok) p.fehler = brutto.meldung;
        else if (z.mitarbeiterId && vergebeneMitarbeiter.has(z.mitarbeiterId)) p.fehler = `${name} ist zweimal in der Liste.`;
        else if (seiten?.ok) {
            const doppelt = (seitenNummern(seiten.wert) ?? []).find(s => vergebeneSeiten.has(s));
            if (doppelt != null) p.fehler = `Seite ${doppelt} ist zwei Mitarbeitern zugeordnet.`;
        }

        if (z.mitarbeiterId) vergebeneMitarbeiter.add(z.mitarbeiterId);
        if (seiten?.ok) (seitenNummern(seiten.wert) ?? []).forEach(s => vergebeneSeiten.add(s));
        if (!p.fehler && !p.fehlt && seiten?.ok && brutto?.ok) {
            speicherbar.push({ mitarbeiterId: Number(z.mitarbeiterId), seiten: seiten.wert, bruttolohn: brutto.wert });
        }
    }

    const alle = Object.values(ergebnis);
    const grund = alle.find(p => p.fehler)?.fehler ?? alle.find(p => p.fehlt)?.fehlt
        ?? (speicherbar.length === 0 ? 'Keine Lohnabrechnung zum Speichern.' : null);
    return { zeilen: ergebnis, speicherbar, grund };
}

const anzahlAbrechnungen = (n: number) => (n === 1 ? '1 Lohnabrechnung' : `${n} Lohnabrechnungen`);

export const speichernText = (n: number) => (n > 0 ? `${anzahlAbrechnungen(n)} speichern` : 'Lohnabrechnungen speichern');

export const erfolgText = (n: number, z: MonatJahr) => `${anzahlAbrechnungen(n)} für ${monatsName(z.monat)} ${z.jahr} gespeichert.`;
