import type { BwaKostengruppe } from '../../bwa/bwaTypen';
import { parseDecimal } from '../../../lib/dezimalZahl';
import { monatsName } from '../../../lib/datum';
import type { FesteKostenDto, FesteKostenEingabe, FesteKostenEntwurf, FesteKostenVorschlag, Rhythmus } from './festeKostenTypen';

/** Reine Regeln des Dialogs „Was zahlen Sie regelmäßig ohne Rechnung?“ (Vorbelegung, Prüfung, Auswahllisten). */

export interface Schnellknopf {
    name: string;
    bezeichnung: string;
    kostengruppe: BwaKostengruppe;
}

const knopf = (name: string, kostengruppe: BwaKostengruppe): Schnellknopf => ({ name, bezeichnung: name, kostengruppe });

export const SCHNELLKNOEPFE: Schnellknopf[] = [
    knopf('Miete', 'RAUM'),
    knopf('Versicherungen', 'VERSICHERUNG_BEITRAG'),
    knopf('Kfz-Steuer', 'FAHRZEUG'),
    knopf('Kfz-Versicherung', 'FAHRZEUG'),
    knopf('Wasser', 'RAUM'),
    knopf('Müll', 'RAUM'),
    knopf('Grundsteuer', 'RAUM'),
    knopf('Bankgebühren', 'ZINSEN_BANK'),
    knopf('Leasing', 'INSTANDHALTUNG_WERKZEUG'),
    knopf('Kammer & Innung', 'VERSICHERUNG_BEITRAG'),
    { name: 'Eigene …', bezeichnung: '', kostengruppe: 'SONSTIGES' },
];

export const RHYTHMUS_OPTIONEN: { value: Rhythmus; label: string }[] = [
    { value: 'MONATLICH', label: 'jeden Monat' },
    { value: 'VIERTELJAEHRLICH', label: 'alle 3 Monate' },
    { value: 'JAEHRLICH', label: 'einmal im Jahr' },
];

const MAX_BETRAG = 9_999_999.99;
const MAX_ZEICHEN = 120;

const zweiStellig = (n: number) => String(n).padStart(2, '0');
const monatVon = (jahr: number, monat: number) => `${jahr}-${zweiStellig(monat)}`;
/** „2026-01-01“ oder „2026-01“ → „2026-01“. */
const nurMonat = (wert: string | null) => (wert ? wert.slice(0, 7) : null);
const alsEntwurfsBetrag = (betrag: number) => betrag.toFixed(2).replace('.', ',');

export function neuerEntwurf(
    vorlage: { bezeichnung: string; kostengruppe: BwaKostengruppe }, nummer: number, heute: Date = new Date(),
): FesteKostenEntwurf {
    return {
        schluessel: `neu:${nummer}`,
        id: null,
        bezeichnung: vorlage.bezeichnung,
        betrag: '',
        rhythmus: 'MONATLICH',
        kostengruppe: vorlage.kostengruppe,
        abMonat: monatVon(heute.getFullYear(), 1),
        bisMonat: null,
        bwaKontonummer: null,
    };
}

export function entwurfAusDto(dto: FesteKostenDto): FesteKostenEntwurf {
    return {
        schluessel: `id:${dto.id}`,
        id: dto.id,
        version: dto.version,
        bezeichnung: dto.bezeichnung,
        betrag: alsEntwurfsBetrag(dto.betrag),
        rhythmus: dto.rhythmus,
        kostengruppe: dto.kostengruppe,
        abMonat: nurMonat(dto.abMonat) ?? '',
        bisMonat: nurMonat(dto.bisMonat),
        bwaKontonummer: dto.bwaKontonummer,
    };
}

/** Weicht die Zeile vom gespeicherten Stand ab? Gleiche Beträge in anderer Schreibweise zählen nicht. */
export function istGeaendert(entwurf: FesteKostenEntwurf, dto: FesteKostenDto): boolean {
    return entwurf.bezeichnung.trim() !== dto.bezeichnung
        || parseDecimal(entwurf.betrag) !== dto.betrag
        || entwurf.rhythmus !== dto.rhythmus
        || entwurf.abMonat !== nurMonat(dto.abMonat)
        || entwurf.bisMonat !== nurMonat(dto.bisMonat);
}

/** Prüft eine Zeile wie der Server und baut daraus die Eingabe für POST/PUT. */
export function pruefeEntwurf(entwurf: FesteKostenEntwurf): { eingabe: FesteKostenEingabe } | { fehler: string } {
    const bezeichnung = entwurf.bezeichnung.trim();
    if (!bezeichnung) return { fehler: 'Bitte angeben, wofür die Kosten sind.' };
    if (bezeichnung.length > MAX_ZEICHEN) return { fehler: `Bitte höchstens ${MAX_ZEICHEN} Zeichen für „Wofür“.` };
    const betrag = parseDecimal(entwurf.betrag);
    if (betrag === null || betrag <= 0) return { fehler: 'Der Betrag muss größer als 0 sein.' };
    if (Math.abs(betrag * 100 - Math.round(betrag * 100)) > 1e-6) {
        return { fehler: 'Bitte den Betrag mit höchstens zwei Stellen nach dem Komma eingeben.' };
    }
    if (betrag > MAX_BETRAG) return { fehler: 'Der Betrag darf höchstens 9.999.999,99 € sein.' };
    if (entwurf.bisMonat && entwurf.bisMonat < entwurf.abMonat) return { fehler: 'Das Ende darf nicht vor dem Beginn liegen.' };
    return {
        eingabe: {
            bezeichnung,
            betrag,
            rhythmus: entwurf.rhythmus,
            kostengruppe: entwurf.kostengruppe,
            abMonat: entwurf.abMonat,
            bisMonat: entwurf.bisMonat,
            bwaKontonummer: entwurf.bwaKontonummer,
            ...(entwurf.version !== undefined ? { version: entwurf.version } : {}),
        },
    };
}

/** Monate zur Auswahl: Januar vor zwei Jahren bis Dezember im nächsten Jahr, plus Werte außerhalb (vorne). */
export function monatsOptionen(heute: Date = new Date(), zusaetzlich: (string | null)[] = []): { value: string; label: string }[] {
    const option = (wert: string) => ({ value: wert, label: `${monatsName(Number(wert.slice(5, 7)))} ${wert.slice(0, 4)}` });
    const jahr = heute.getFullYear();
    const bereich: string[] = [];
    for (let j = jahr - 2; j <= jahr + 1; j++) {
        for (let m = 1; m <= 12; m++) bereich.push(monatVon(j, m));
    }
    const fremd = [...new Set(zusaetzlich.filter((w): w is string => !!w && !bereich.includes(w)))].sort();
    return [...fremd, ...bereich].map(option);
}

/** „Übernehmen“: der Vorschlag des Steuerberaters als monatliche feste Kosten ab Januar. */
export function vorschlagAlsEingabe(vorschlag: FesteKostenVorschlag, jahr: number): FesteKostenEingabe {
    return {
        bezeichnung: vorschlag.bezeichnung,
        betrag: vorschlag.betragJeMonat,
        rhythmus: 'MONATLICH',
        kostengruppe: vorschlag.kostengruppe,
        abMonat: monatVon(jahr, 1),
        bisMonat: null,
        bwaKontonummer: vorschlag.kontonummer,
    };
}
