import { BUCHUNGSZEIT_LABELS, pruefeArbeitszeit, WOCHENTAGE, type ArbeitszeitEntwurf } from '../zeitkonto/arbeitszeitInput';
import type { Arbeitszeit, Zeitkontenmodell, ZeitkontoStatus, ZeitkontoWechsel } from '../../types/zeitkonto';

/** Reine Regeln für Arbeitszeit und Zeitkonto am Mitarbeiter. Ohne React, einzeln getestet. */

// Der Beginn (buchungStartZeit) ist nicht mehr sichtbar (Issue #270) und zählt
// deshalb nicht als Abweichung von der Vorlage.
export const arbeitszeitenGleich = (links: Arbeitszeit, rechts: Arbeitszeit) => WOCHENTAGE.every(tag => links[tag.key] === rechts[tag.key])
    && (links.buchungEndeZeit?.slice(0, 5) ?? null) === (rechts.buchungEndeZeit?.slice(0, 5) ?? null);

/** „Vorlage „Vollzeit““, „weicht von „Vollzeit“ ab“ oder „eigene Arbeitszeit“. */
export function beschreibeArbeitszeit(version: ZeitkontoStatus['aktuell'], modelle: Zeitkontenmodell[]) {
    if (!version?.vorlageId) return 'eigene Arbeitszeit';
    const vorlage = modelle.find(modell => modell.id === version.vorlageId);
    if (!vorlage) return 'Arbeitszeit-Vorlage';
    const gleich = arbeitszeitenGleich(version.arbeitszeit, vorlage.arbeitszeit);
    return gleich ? `Vorlage „${vorlage.bezeichnung}“` : `weicht von „${vorlage.bezeichnung}“ ab`;
}

/** Ein Tag `yyyy-MM-dd` als deutsches Datum, ohne Zeitzonen-Verschiebung. */
export const tagAnzeige = (tag: string) => new Date(`${tag}T00:00:00`).toLocaleDateString('de-DE');

export interface WechselEingaben {
    status: ZeitkontoStatus;
    modelle: Zeitkontenmodell[];
    stichtag: string;
    vorlageId: string;
    abweichung: boolean;
    arbeitszeit: ArbeitszeitEntwurf;
}

/**
 * Baut den Wechsel-Request für Vorschau und Übernehmen. Wirft mit verständlicher
 * Meldung, wenn Stichtag, Vorlage oder eigene Zeiten fehlen bzw. nicht passen.
 */
export function baueWechselRequest({ status, modelle, stichtag, vorlageId, abweichung, arbeitszeit }: WechselEingaben): ZeitkontoWechsel {
    const vorlage = modelle.find(m => m.id === Number(vorlageId));
    if (!stichtag) throw new Error('Bitte ein Gültig-ab-Datum wählen.');
    if (!vorlageId) throw new Error('Bitte eine Arbeitszeit-Vorlage wählen oder eigene Zeiten festlegen.');
    const eigene = !vorlage || abweichung ? pruefeArbeitszeit(arbeitszeit, BUCHUNGSZEIT_LABELS) : null;
    return {
        gueltigVon: stichtag,
        expectedMitarbeiterVersion: status.mitarbeiterVersion,
        expectedLetzteVersionId: status.letzteVersion?.id ?? null,
        expectedLetzteVersion: status.letzteVersion?.version ?? null,
        vorlageId: vorlage?.id ?? null,
        expectedVorlageVersion: vorlage?.version ?? null,
        arbeitszeit: eigene,
    };
}
