import { giltAlsBezahlt, istBezahlbar } from '../../../components/kasse/zahlungsartRegeln';
import { heuteIso } from '../../../lib/datum';
import type { Beleg, Zahlungsart } from '../../../types';
import { istRechnung } from './platz';
import { laeuftUeberKasse } from './kassenWirkung';

/** Reine Regeln zu „Womit bezahlt?“: Auswahl im Fenster hin und Zahlungsart aus den Stammdaten zurück. */

export type Zahlweg = 'OFFEN' | 'BANK' | 'KARTE' | 'BAR' | 'PRIVAT' | 'ANDERS';

const FEST: Record<'BANK' | 'KARTE' | 'BAR' | 'PRIVAT', string> = {
    BANK: 'Überweisung', KARTE: 'EC-Karte', BAR: 'Bar', PRIVAT: 'Privat bezahlt',
};
/** „Rechnung“ heißt in den Stammdaten: wird später bezahlt. */
const NOCH_OFFEN = 'Rechnung';

const OPTIONEN: { wert: Zahlweg; text: string }[] = [
    { wert: 'OFFEN', text: 'Noch nicht' }, { wert: 'BANK', text: 'Bank' }, { wert: 'KARTE', text: 'EC-Karte' },
    { wert: 'BAR', text: 'Bar' }, { wert: 'PRIVAT', text: 'Privat' }, { wert: 'ANDERS', text: 'Anders' },
];

/** Zahlstand des Belegs. Hat er selbst keinen (`null` = nie gewählt), gilt der einer schon vorhandenen Rechnung. */
export const rechnungBezahlt = (beleg: Beleg) => (beleg.eingangsrechnungBezahlt ?? beleg.vorhandenesDokument?.bezahlt) === true;

/** Vorbelegung für „Bezahlt am“. Leer, wenn die Rechnung bezahlt ist, aber niemand weiß, seit wann. */
export function bezahltAmAus(beleg: Beleg): string {
    if (!rechnungBezahlt(beleg)) return beleg.belegDatum ?? heuteIso();
    return (beleg.eingangsrechnungBezahlt == null ? beleg.vorhandenesDokument?.bezahltAm : beleg.eingangsrechnungBezahltAm) ?? '';
}

export type ZahlstandGrund = 'VORAUSKASSE' | 'LAUT_RECHNUNG';

/** Warum „bezahlt“ vorgewählt ist. */
export const GRUND_TEXT: Record<ZahlstandGrund, string> = {
    VORAUSKASSE: 'Bei diesem Lieferanten zahlst du im Voraus.',
    LAUT_RECHNUNG: 'Laut Rechnung schon bezahlt.',
};

/** Der Zahlstand steht fest: geprüft, selbst gewählt oder an der schon vorhandenen Rechnung. Vorschläge zählen dann nicht. */
export const zahlstandBekannt = (beleg: Beleg) =>
    beleg.status !== 'NEU' || beleg.eingangsrechnungBezahlt != null || beleg.vorhandenesDokument?.bezahlt != null;

export function zahlstandGrundAus(beleg: Beleg): ZahlstandGrund | null {
    return !zahlstandBekannt(beleg) && beleg.zahlstandVorschlag?.bezahlt ? beleg.zahlstandVorschlag.grund : null;
}

/** Vorbelegung aus dem gescannten Beleg. `null` = der Nutzer muss es sagen. */
export function zahlwegAus(beleg: Beleg, art: string, grund = zahlstandGrundAus(beleg)): Zahlweg | null {
    const zahlungsart = beleg.zahlungsart?.trim() || (laeuftUeberKasse(beleg.belegKategorie) ? FEST.BAR : '');
    if (istRechnung(art) && !giltAlsBezahlt(zahlungsart) && !rechnungBezahlt(beleg) && !grund) return 'OFFEN';
    if (!zahlungsart || zahlungsart === NOCH_OFFEN) return grund && istRechnung(art) ? 'BANK' : null;
    const fest = (Object.keys(FEST) as (keyof typeof FEST)[]).find(weg => FEST[weg] === zahlungsart);
    return fest ?? 'ANDERS';
}

/** Ein Kassenbon ist immer schon bezahlt, deshalb fehlt dort „Noch nicht“. */
export function zahlwegOptionen(art: string, mitAndere: boolean) {
    return OPTIONEN.filter(o => (o.wert !== 'OFFEN' || istRechnung(art)) && (o.wert !== 'ANDERS' || mitAndere));
}

/** Übrige Zahlungsarten der Stammdaten; ein gespeicherter Wert bleibt wählbar, auch wenn er dort fehlt. */
export function andereZahlungsarten(stammdaten: Zahlungsart[], gespeichert: string): string[] {
    const schonDa = [...Object.values(FEST), NOCH_OFFEN];
    const namen = [...stammdaten].sort((a, b) => a.sortierung - b.sortierung).map(z => z.bezeichnung).filter(n => !schonDa.includes(n));
    return !gespeichert || schonDa.includes(gespeichert) || namen.includes(gespeichert) ? namen : [...namen, gespeichert];
}

/** Zahlungsart für den Server. Offene Rechnungen behalten eine erkannte Lastschrift oder Überweisung. */
export function zahlungsartFuer(art: string, weg: Zahlweg | null, andere: string, vorher: string | null | undefined): string | null {
    const spaeter = vorher && !giltAlsBezahlt(vorher) ? vorher : null;
    if (!istBezahlbar(art)) return vorher === FEST.BAR ? NOCH_OFFEN : vorher ?? null;
    if (weg === 'OFFEN') return spaeter ?? NOCH_OFFEN;
    if (weg === null) return vorher ?? null;
    return weg === 'ANDERS' ? andere || null : FEST[weg];
}

export function zahlungsstand(art: string, weg: Zahlweg | null, bezahltAm: string): { zahlungsstatus?: 'BEZAHLT' | 'OFFEN'; bezahltAm?: string | null } {
    if (!istBezahlbar(art) || weg === null) return {};
    if (weg === 'OFFEN') return { zahlungsstatus: 'OFFEN', bezahltAm: null };
    return { zahlungsstatus: 'BEZAHLT', bezahltAm: bezahltAm || heuteIso() };
}
