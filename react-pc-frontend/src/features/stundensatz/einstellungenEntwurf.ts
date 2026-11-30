import { formatDecimalInput } from '../../lib/numberInput';
import { validateNumberDrafts } from '../../lib/numberDrafts';
import type { EinstellungenAnfrage, StundensatzErgebnis } from './stundensatzTypen';

/** Feldtexte für interne Stunden, Gewinn, Wagnis und Auf-/Abschläge je Abteilung. */
export interface EinstellungenEntwuerfe {
    interne: string;
    gewinn: string;
    wagnis: string;
    aufschlaege: Record<number, string>;
}

export type EinstellungenPruefung =
    | { gueltig: true; anfrage: EinstellungenAnfrage; unveraendert: boolean }
    | { gueltig: false; meldung: string };

export function entwuerfeAus(ergebnis: StundensatzErgebnis): EinstellungenEntwuerfe {
    const { einstellungen } = ergebnis;
    return {
        interne: formatDecimalInput(einstellungen.interneQuoteProzent),
        gewinn: formatDecimalInput(einstellungen.gewinnProzent),
        wagnis: formatDecimalInput(einstellungen.wagnisProzent),
        aufschlaege: Object.fromEntries(ergebnis.abteilungen.map(a => [a.abteilungId, formatDecimalInput(a.aufschlagEuro)])),
    };
}

const PROZENT = { required: true, min: 0, maxDecimalPlaces: 2 } as const;

/**
 * Prüft alle Einstellungen auf einmal (Grenzen wie der Server) und baut die
 * vollständige Anfrage. `unveraendert` = nichts zu speichern.
 */
export function pruefeEinstellungen(entwuerfe: EinstellungenEntwuerfe, ergebnis: StundensatzErgebnis): EinstellungenPruefung {
    const grund = validateNumberDrafts(
        { interne: entwuerfe.interne, gewinn: entwuerfe.gewinn, wagnis: entwuerfe.wagnis },
        {
            interne: { ...PROZENT, label: 'Interne Stunden', max: 100 },
            gewinn: { ...PROZENT, label: 'Gewinn', max: 100 },
            wagnis: { ...PROZENT, label: 'Wagnis', max: 50 },
        },
    );
    if (!grund.valid) return { gueltig: false, meldung: grund.message };

    const abteilungAufschlaege: EinstellungenAnfrage['abteilungAufschlaege'] = [];
    for (const abteilung of ergebnis.abteilungen) {
        const pruefung = validateNumberDrafts(
            { aufschlag: entwuerfe.aufschlaege[abteilung.abteilungId] ?? '' },
            { aufschlag: { label: `Aufschlag für ${abteilung.name}`, required: true, min: -1000, max: 1000, maxDecimalPlaces: 2 } },
        );
        if (!pruefung.valid) return { gueltig: false, meldung: pruefung.message };
        abteilungAufschlaege.push({ abteilungId: abteilung.abteilungId, aufschlagEuro: pruefung.values.aufschlag as number });
    }

    const anfrage: EinstellungenAnfrage = {
        interneQuoteProzent: grund.values.interne as number,
        gewinnProzent: grund.values.gewinn as number,
        wagnisProzent: grund.values.wagnis as number,
        abteilungAufschlaege,
    };
    return { gueltig: true, anfrage, unveraendert: istUnveraendert(anfrage, ergebnis) };
}

function istUnveraendert(anfrage: EinstellungenAnfrage, ergebnis: StundensatzErgebnis): boolean {
    const e = ergebnis.einstellungen;
    if (anfrage.interneQuoteProzent !== e.interneQuoteProzent || anfrage.gewinnProzent !== e.gewinnProzent
        || anfrage.wagnisProzent !== e.wagnisProzent) return false;
    return anfrage.abteilungAufschlaege.every(a =>
        ergebnis.abteilungen.find(b => b.abteilungId === a.abteilungId)?.aufschlagEuro === a.aufschlagEuro);
}
