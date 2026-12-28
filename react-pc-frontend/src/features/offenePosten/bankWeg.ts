import { fehlendeAngabenVon, type Eingangsrechnung } from './eingangsrechnung';

const PRUEFEN = 'Bankverbindung prüfen';

/** Gründe unter „Bitte prüfen“, die man in den Bankdaten des Lieferanten erledigt (Texte vom Server). */
const PRUEF_GRUENDE = [
    'Neue Bankverbindung – bitte beim Lieferanten telefonisch prüfen',
    'Rechnung nennt eine deaktivierte Bankverbindung – bitte beim Lieferanten prüfen',
];

/** Sperrgründe der Sammelüberweisung (Texte vom Server) und was man in den Bankdaten tun muss. */
const AKTION_JE_SPERRGRUND: Partial<Record<string, string>> = {
    'Keine Bankverbindung beim Lieferanten': 'Bankverbindung hinterlegen',
    'Bankverbindung noch nicht bestätigt': PRUEFEN,
    'Rechnung nennt eine deaktivierte Bankverbindung': PRUEFEN,
    'Mehrere Bankverbindungen – bitte eine als Standard festlegen': 'Standard festlegen',
};

export interface BankWeg {
    /** Satz für die Zeile; `null`, wenn er schon unter „Bitte prüfen“ steht. */
    grund: string | null;
    /** Beschriftung des Links zu den Bankdaten. */
    aktion: string;
}

/** Woran es bei der Bankverbindung hängt und wie es weitergeht; `null`, wenn dort nichts zu tun ist. */
export function bankWeg(
    item: Pick<Eingangsrechnung, 'lieferantId' | 'bezahlt' | 'fehlendeAngaben' | 'ueberweisungSperrgrund'>,
): BankWeg | null {
    if (item.bezahlt || !item.lieferantId) return null;
    if (fehlendeAngabenVon(item).some(grund => PRUEF_GRUENDE.includes(grund))) return { grund: null, aktion: PRUEFEN };
    const grund = item.ueberweisungSperrgrund;
    const aktion = grund ? AKTION_JE_SPERRGRUND[grund] : undefined;
    return grund && aktion ? { grund, aktion } : null;
}

/** Reiter „Bankdaten“ des Lieferanten; dasselbe Ziel wie in der Glocke. */
export function bankdatenPfad(lieferantId: number): string {
    return `/lieferanten?lieferantId=${encodeURIComponent(lieferantId)}&tab=bankverbindungen`;
}
