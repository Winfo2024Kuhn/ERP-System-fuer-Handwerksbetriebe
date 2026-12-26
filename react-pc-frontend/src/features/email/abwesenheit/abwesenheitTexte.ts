import { isoDatum, parseIsoDatum } from '../../../lib/datum';
import { formatIsoDatumDe } from '../../../lib/urlaubstage';
import type { AbwesenheitStatus, Zeitraum } from './abwesenheitApi';

/** Um wen es geht: man selbst, ein anderer Benutzer (Admin) oder der ganze Betrieb. */
export type Wer = { art: 'du' } | { art: 'person'; name: string } | { art: 'betrieb' };

const TAG_MS = 24 * 60 * 60 * 1000;

/** Tage samt erstem und letztem; 0 bei fehlenden oder verdrehten Daten. Gerundet wegen der Zeitumstellung. */
export function tageAnzahl(von: string, bis: string): number {
    const [a, b] = [parseIsoDatum(von), parseIsoDatum(bis)];
    return a && b && b >= a ? Math.round((b.getTime() - a.getTime()) / TAG_MS) + 1 : 0;
}

export function zeitraumText(von: string, bis: string): string {
    return von === bis ? formatIsoDatumDe(von) : `${formatIsoDatumDe(von)} bis ${formatIsoDatumDe(bis)}`;
}

/** Was die automatische Antwort gerade tut, in einem Satz. Der Status kommt vom Server, nie aus der Uhr des Browsers. */
export function statusSatz({ von, bis, status }: Zeitraum & { status: AbwesenheitStatus }): string {
    switch (status) {
        case 'AKTIV': return `Antwortet gerade automatisch, bis ${formatIsoDatumDe(bis)}`;
        case 'GEPLANT': return `Antwortet automatisch ${von === bis ? 'am' : 'vom'} ${zeitraumText(von, bis)}`;
        case 'AUS': return `Ausgeschaltet: ${zeitraumText(von, bis)}`;
        case 'ABGELAUFEN': return `Vorbei: ${zeitraumText(von, bis)}`;
    }
}

function wiederDa(wer: Wer): string {
    if (wer.art === 'du') return 'bist du wieder da';
    return wer.art === 'betrieb' ? 'seid ihr wieder da' : `ist ${wer.name} wieder da`;
}

/** „19 Tage, ab 11.01.2027 bist du wieder da“, oder `null`, solange der Zeitraum nicht stimmt. */
export function dauerText(von: string, bis: string, wer: Wer): string | null {
    const tage = tageAnzahl(von, bis);
    const danach = parseIsoDatum(bis);
    if (!tage || !danach) return null;
    danach.setDate(danach.getDate() + 1);
    return `${tage} ${tage === 1 ? 'Tag' : 'Tage'}, ab ${formatIsoDatumDe(isoDatum(danach))} ${wiederDa(wer)}`;
}
