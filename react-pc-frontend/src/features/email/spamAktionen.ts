import { CheckCircle2, Inbox, ShieldCheck, ShieldX, type LucideIcon } from 'lucide-react';
import type { EmailOrdnerWert } from './emailCenterModel';
import type { VerschiebeZiel } from './emailOrdner';

/**
 * Die Knöpfe aus der Tabelle „Knopf → Kategorie → Urteil“ (Spec Spam-Einordnung, §2). `verdachtVerwerfen` ist
 * „Kein Spam“ am Hinweis „Vielleicht Spam“ im Posteingang: gleicher Aufruf, aber die Mail bleibt liegen.
 */
export type EinordnungsArt = 'spam' | 'keinSpam' | 'keinNewsletter' | 'newsletterBestaetigen' | 'verdachtVerwerfen';

export interface EinordnungsRegel {
    /** Letzter Teil von `POST /api/emails/{id}/…`. */
    pfad: string;
    label: string;
    icon: LucideIcon;
    erfolg: (n: number) => string;
    /** Ersatztext, wenn der Server für eine einzelne Mail keine Meldung schickt. */
    fehler: string;
    teilFehler: (fehlgeschlagen: number, gesamt: number) => string;
    /** Die Mail bleibt in der Liste, nur der Hinweis „Vielleicht Spam“ verschwindet. */
    bleibtLiegen?: true;
}

const zurueckImPosteingang = (einzeln: string) => (n: number) =>
    (n === 1 ? `${einzeln} Die E-Mail liegt wieder im Posteingang.` : `${n} E-Mails liegen wieder im Posteingang.`);
const POSTEINGANG_FEHLER = 'Die E-Mail konnte nicht zurück in den Posteingang gelegt werden. Bitte noch einmal versuchen.';
const posteingangTeilFehler = (f: number, m: number) => `${f} von ${m} E-Mails konnten nicht zurück in den Posteingang gelegt werden. Bitte noch einmal versuchen.`;

export const EINORDNUNG: Record<EinordnungsArt, EinordnungsRegel> = {
    spam: {
        pfad: 'mark-spam', label: 'Als Spam markieren', icon: ShieldX,
        erfolg: n => (n === 1 ? 'Als Spam markiert.' : `${n} E-Mails als Spam markiert.`),
        fehler: 'Die E-Mail konnte nicht als Spam markiert werden. Bitte noch einmal versuchen.',
        teilFehler: (f, m) => `${f} von ${m} E-Mails konnten nicht als Spam markiert werden. Bitte noch einmal versuchen.`,
    },
    keinSpam: {
        pfad: 'mark-not-spam', label: 'Kein Spam', icon: ShieldCheck,
        erfolg: zurueckImPosteingang('Kein Spam.'), fehler: POSTEINGANG_FEHLER, teilFehler: posteingangTeilFehler,
    },
    keinNewsletter: {
        pfad: 'mark-not-newsletter', label: 'Kein Newsletter', icon: Inbox,
        erfolg: zurueckImPosteingang('Kein Newsletter.'), fehler: POSTEINGANG_FEHLER, teilFehler: posteingangTeilFehler,
    },
    newsletterBestaetigen: {
        pfad: 'confirm-newsletter', label: 'Newsletter bestätigen', icon: CheckCircle2,
        erfolg: n => (n === 1 ? 'Newsletter bestätigt.' : `${n} Newsletter bestätigt.`),
        fehler: 'Der Newsletter konnte nicht bestätigt werden. Bitte noch einmal versuchen.',
        teilFehler: (f, m) => `${f} von ${m} Newsletter konnten nicht bestätigt werden. Bitte noch einmal versuchen.`,
    },
    verdachtVerwerfen: {
        pfad: 'mark-not-spam', label: 'Kein Spam', icon: ShieldCheck, bleibtLiegen: true,
        erfolg: n => (n === 1 ? 'Hinweis entfernt. Die E-Mail bleibt im Posteingang.' : `Hinweis bei ${n} E-Mails entfernt.`),
        fehler: 'Der Hinweis konnte nicht entfernt werden. Bitte noch einmal versuchen.',
        teilFehler: (f, m) => `Bei ${f} von ${m} E-Mails konnte der Hinweis nicht entfernt werden. Bitte noch einmal versuchen.`,
    },
};

/** Ordner ohne Einordnung: Gesendetes, Gelöschtes und Entwürfe ordnet niemand als Spam ein. */
const OHNE_EINORDNUNG: ReadonlyArray<EmailOrdnerWert> = ['sent', 'trash', 'drafts'];

/**
 * Welche Einordnungs-Knöpfe in welcher Reihenfolge erscheinen – dieselbe Liste für den Kopf der Mail und die
 * Sammelleiste. `spamFaehig`: Mindestens eine Mail darf in den Spam (zugeordnete Mails nie).
 */
export function einordnungsKnoepfe(ordner: EmailOrdnerWert | null, spamFaehig: boolean): EinordnungsArt[] {
    if (ordner === 'spam') return ['keinSpam'];
    if (ordner !== null && OHNE_EINORDNUNG.includes(ordner)) return [];
    const zuerst: EinordnungsArt[] = ordner === 'newsletter' ? ['keinNewsletter', 'newsletterBestaetigen'] : [];
    return spamFaehig ? [...zuerst, 'spam'] : zuerst;
}

export const verschobenText = (n: number, ziel: string) =>
    (n === 1 ? `E-Mail nach ${ziel} verschoben.` : `${n} E-Mails nach ${ziel} verschoben.`);

/** Der Server übergeht beim Verschieben nach Spam zugeordnete Mails still; sonst ist der Grund unbekannt. */
export function nichtVerschobenText(rest: number, gesamt: number, ziel: VerschiebeZiel): string {
    if (ziel === 'spam') {
        return gesamt === 1
            ? 'Die E-Mail gehört zu einem Projekt, einer Anfrage oder einem Lieferanten und bleibt, wo sie ist.'
            : `${rest} von ${gesamt} E-Mails gehören zu einem Projekt, einer Anfrage oder einem Lieferanten und bleiben, wo sie sind.`;
    }
    return gesamt === 1 ? 'Die E-Mail wurde nicht verschoben.' : `${rest} von ${gesamt} E-Mails wurden nicht verschoben.`;
}
