import { formatDecimalInput } from '../../lib/numberInput';
import { validateNumberDrafts } from '../../lib/numberDrafts';
import type { BwaKostengruppe, BwaPosition, BwaPositionAnfrage } from './bwaTypen';

/** Feldtexte einer BWA-Zeile im Formular. */
export interface ZeilenEntwurf {
    kontonummer: string;
    bezeichnung: string;
    betragMonat: string;
    betragKumuliert: string;
    kostengruppe: BwaKostengruppe;
}

export type ZeilenPruefung = { gueltig: true; anfrage: BwaPositionAnfrage } | { gueltig: false; meldung: string };

const alsText = (wert: number | null) => (wert === null ? '' : formatDecimalInput(wert));

export function zeilenEntwurfAus(position: BwaPosition): ZeilenEntwurf {
    return {
        kontonummer: position.kontonummer,
        bezeichnung: position.bezeichnung,
        betragMonat: alsText(position.betragMonat),
        betragKumuliert: alsText(position.betragKumuliert),
        kostengruppe: position.kostengruppe,
    };
}

export const leererZeilenEntwurf = (): ZeilenEntwurf => ({
    kontonummer: '', bezeichnung: '', betragMonat: '', betragKumuliert: '', kostengruppe: 'SONSTIGES',
});

const BETRAG = { min: -10_000_000, max: 10_000_000, maxDecimalPlaces: 2 } as const;

/** Prüft die Zeile wie der Server und baut die Anfrage. */
export function pruefeZeile(entwurf: ZeilenEntwurf): ZeilenPruefung {
    const kontonummer = entwurf.kontonummer.trim();
    const bezeichnung = entwurf.bezeichnung.trim();
    if (!bezeichnung) return { gueltig: false, meldung: 'Bitte eine Bezeichnung eintragen.' };
    if (bezeichnung.length > 200) return { gueltig: false, meldung: 'Die Bezeichnung darf höchstens 200 Zeichen haben.' };
    if (kontonummer.length > 10) return { gueltig: false, meldung: 'Die Kontonummer darf höchstens 10 Zeichen haben.' };
    const betraege = validateNumberDrafts(
        { monat: entwurf.betragMonat, kumuliert: entwurf.betragKumuliert },
        { monat: { ...BETRAG, label: 'Betrag im Monat' }, kumuliert: { ...BETRAG, label: 'Betrag bis Monat' } },
    );
    if (!betraege.valid) return { gueltig: false, meldung: betraege.message };
    const { monat, kumuliert } = betraege.values;
    if (monat === null && kumuliert === null) return { gueltig: false, meldung: 'Bitte einen Betrag eintragen.' };
    return {
        gueltig: true,
        anfrage: { kontonummer, bezeichnung, betragMonat: monat, betragKumuliert: kumuliert, kostengruppe: entwurf.kostengruppe },
    };
}
