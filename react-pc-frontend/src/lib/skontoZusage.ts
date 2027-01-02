/**
 * Skonto, das dem Kunden schon zugesagt ist (Angebot, Auftragsbestätigung …). Schlechter stellen geht nur
 * nach Rückfrage; dieselbe Regel prüft der Server beim Speichern.
 */
import { formatProzent } from './dezimalZahl';
import type { SkontoWerte } from './skonto';

/** `skontoZusage` am Dokument, nur in Antworten. */
export interface SkontoZusage extends SkontoWerte {
    dokumentNummer: string;
    /** Dokumentart als Beschriftung, z. B. „Angebot“. */
    dokumentArt: string;
}

/** Aus, weniger Prozent oder weniger Tage. Ohne Bezug ist nichts schlechter. */
export function istSchlechter(wert: SkontoWerte | null, als: SkontoWerte | null | undefined): boolean {
    if (!als) return false;
    return !wert || wert.prozent < als.prozent || wert.tage < als.tage;
}

/** „im Angebot AN-2027-001“ bzw. „in der Auftragsbestätigung AB-2027-001“. */
function ort({ dokumentArt, dokumentNummer }: SkontoZusage): string {
    return `${/angebot$/i.test(dokumentArt) ? 'im' : 'in der'} ${dokumentArt} ${dokumentNummer}`;
}

const kurz = ({ prozent, tage }: SkontoZusage) => `${formatProzent(prozent)}, ${tage}\u00a0${tage === 1 ? 'Tag' : 'Tage'}`;

export const zugesagtText = (zusage: SkontoZusage): string => `Zugesagt ${ort(zusage)}: ${kurz(zusage)}`;

export const wenigerAlsZugesagt = (zusage: SkontoZusage): string => `Weniger Skonto als ${ort(zusage)} zugesagt (${kurz(zusage)}).`;

export function rueckfrageText(zusage: SkontoZusage): string {
    const stelle = ort(zusage);
    return `${stelle[0].toUpperCase()}${stelle.slice(1)} sind dem Kunden ${formatProzent(zusage.prozent)} Skonto bei Zahlung in `
        + `${zusage.tage}\u00a0${zusage.tage === 1 ? 'Tag' : 'Tagen'} zugesagt. Liegt ihm das schon vor, darf er sich darauf verlassen.`;
}

/**
 * Hat der Server das Speichern (409) wegen der Zusage abgelehnt? Ein 409 kommt auch bei zurückgesetztem Stand, deshalb
 * muss die eigene Eingabe wirklich schlechter sein und die Meldung vom zugesagten Skonto sprechen.
 */
export function istZusageKonflikt(antwort: unknown, eingabe: SkontoWerte | null, zusage: SkontoZusage | null): zusage is SkontoZusage {
    const meldung = (antwort as { message?: unknown } | null)?.message;
    return istSchlechter(eingabe, zusage) && typeof meldung === 'string' && meldung.includes('Skonto') && meldung.includes('zugesagt');
}
