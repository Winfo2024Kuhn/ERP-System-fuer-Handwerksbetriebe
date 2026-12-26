import { formatIsoDatumDe, formatUrlaubstage } from '../../lib/urlaubstage';
import type { AntragEingabe, AntragStatus, AntragTyp, MeinAntrag, UrlaubsVorschau } from './meinUrlaubApi';

/** Texte rund um Urlaubsanträge, für die eigenen gleicher Wortlaut wie in der Handy-App (`lib/urlaubsantrag.ts`). */

export const TYPEN: { wert: AntragTyp; text: string }[] = [
    { wert: 'URLAUB', text: 'Urlaub' },
    { wert: 'ZEITAUSGLEICH', text: 'Zeitausgleich' },
    { wert: 'FORTBILDUNG', text: 'Fortbildung' },
    { wert: 'KRANKHEIT', text: 'Krankheit' },
];

const STATUS: Record<AntragStatus, string> = { OFFEN: 'Offen', GENEHMIGT: 'Genehmigt', ABGELEHNT: 'Abgelehnt', STORNIERT: 'Storniert' };

const IM_SATZ: Record<AntragTyp, string> = {
    URLAUB: 'Deinen Urlaubsantrag', KRANKHEIT: 'Deine Krankmeldung', FORTBILDUNG: 'Deinen Fortbildungsantrag', ZEITAUSGLEICH: 'Deinen Zeitausgleichsantrag',
};

/** Was nach der Genehmigung besteht: nicht mehr der Antrag, sondern die Abwesenheit selbst. */
const BESTEHT: Record<AntragTyp, string> = {
    URLAUB: 'Dein Urlaub', KRANKHEIT: 'Deine Krankmeldung', FORTBILDUNG: 'Deine Fortbildung', ZEITAUSGLEICH: 'Dein Zeitausgleich',
};

export const istAntragStatus = (wert: string | null): wert is AntragStatus => wert !== null && Object.hasOwn(STATUS, wert);
export const statusText = (status: AntragStatus) => STATUS[status];
export const typText = (typ: AntragTyp) => TYPEN.find((t) => t.wert === typ)?.text ?? 'Abwesenheit';

export const zeitraumText = ({ von, bis }: { von: string; bis: string }) =>
    (von === bis ? formatIsoDatumDe(von) : `${formatIsoDatumDe(von)} bis ${formatIsoDatumDe(bis)}`);

/** „vom 23.12.2026 bis 10.01.2027“ oder „am 23.12.2026“. */
export const vomZeitraum = (zeitraum: { von: string; bis: string }) =>
    `${zeitraum.von === zeitraum.bis ? 'am' : 'vom'} ${zeitraumText(zeitraum)}`;

/** Rückfrage, wenn der Antrag sofort weg ist. Genehmigt trifft das nur die Geschäftsführung. */
export const zurueckziehenFrage = (antrag: MeinAntrag) =>
    `${IM_SATZ[antrag.typ]} ${vomZeitraum(antrag)} zurückziehen? ${antrag.status === 'GENEHMIGT'
        ? 'Er wird sofort storniert, eingetragene Tage verschwinden aus dem Kalender.'
        : 'Du kannst danach jederzeit neu beantragen.'}`;

/** Rückfrage bei Genehmigtem: Erst ein Admin entscheidet. */
export const rueckzugFrage = (antrag: MeinAntrag) => `${BESTEHT[antrag.typ]} ${vomZeitraum(antrag)} bleibt bestehen, bis ein Admin zustimmt.`;

/** Öffnet das vorbefüllte Formular in den E-Mail-Einstellungen, wie der Vorschlag der Glocke. */
export const abwesenheitLink = ({ von, bis }: MeinAntrag) =>
    `/email-einstellungen?reiter=abwesenheit&von=${encodeURIComponent(von)}&bis=${encodeURIComponent(bis)}`;

const urlaubstage = (tage: number) => `${formatUrlaubstage(tage)} ${tage === 1 ? 'Urlaubstag' : 'Urlaubstage'}`;

/** Was der gewählte Zeitraum kostet, in einem Satz. */
export function kostenSatz({ arbeitstage, verbleibend, reicht }: UrlaubsVorschau): string {
    if (!reicht) {
        return verbleibend !== null && verbleibend < arbeitstage
            ? `Das reicht nicht: Du brauchst ${urlaubstage(arbeitstage)}, hast aber nur noch ${formatUrlaubstage(verbleibend)}.`
            : 'Das reicht nicht: Ein Teil deines Resturlaubs verfällt vor diesen Tagen.';
    }
    if (arbeitstage === 0) return 'In diesem Zeitraum liegt kein Arbeitstag.';
    if (verbleibend === null) return arbeitstage === 1 ? 'Das ist 1 Arbeitstag.' : `Das sind ${formatUrlaubstage(arbeitstage)} Arbeitstage.`;
    const danach = verbleibend - arbeitstage;
    return `Kostet ${urlaubstage(arbeitstage)}, danach ${danach === 1 ? 'bleibt' : 'bleiben'} ${formatUrlaubstage(danach)}.`;
}

/** Warum sich der Antrag noch nicht stellen lässt; steht als Hinweis am gesperrten Knopf. */
export function sperrGrund({ typ, von, bis }: AntragEingabe, vorschau: UrlaubsVorschau | null): string | undefined {
    if (!von) return 'Wähl den ersten Tag aus.';
    if (!bis) return 'Wähl den letzten Tag aus.';
    if (bis < von) return 'Der letzte Tag liegt vor dem ersten.';
    return typ === 'URLAUB' && vorschau && !vorschau.reicht ? 'Dein Resturlaub reicht nicht.' : undefined;
}
