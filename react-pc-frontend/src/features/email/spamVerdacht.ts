import type { EmailItem, FolderType } from './emailCenterModel';

/**
 * „Vielleicht Spam“: Die Spam-Prüfung war unsicher, die Mail bleibt im Posteingang und trägt einen Hinweis.
 * Reine Regeln für Filter, Adresse und Hinweis – ohne React, damit sie ohne Seite testbar sind.
 */

/** Text des Hinweises, des Schilds in der Liste, des Filters und der Glocke. */
export const VIELLEICHT_SPAM = 'Vielleicht Spam';

/** Parameter in der Adresse des E-Mail-Centers und beim Server (`GET /api/emails/inbox?verdacht=true`). */
export const VERDACHT_PARAM = 'verdacht';

/** Ist der Filter „Vielleicht Spam“ an? Nur im Posteingang. */
export function verdachtFilterAktiv(ordner: FolderType, params: URLSearchParams): boolean {
    return ordner === 'inbox' && params.get(VERDACHT_PARAM) === 'true';
}

/** Adresse im E-Mail-Center (Ordner, optional Mail); ein aktiver Filter bleibt erhalten. */
export function emailCenterPfad(ordner: FolderType, emailId?: number | null, nurVerdacht = false): string {
    const pfad = emailId != null ? `/emails/${ordner}/${emailId}` : `/emails/${ordner}`;
    return nurVerdacht ? `${pfad}?${VERDACHT_PARAM}=true` : pfad;
}

/** Nimmt nach „Kein Spam“ Hinweis und Grund bei den genannten Mails weg; sonst bleibt die Liste dieselbe. */
export function ohneVerdacht<T extends Pick<EmailItem, 'id' | 'spamVerdacht' | 'spamVerdachtGrund'>>(emails: T[], ids: number[]): T[] {
    const weg = new Set(ids);
    if (!emails.some(email => weg.has(email.id))) return emails;
    return emails.map(email => (weg.has(email.id) ? { ...email, spamVerdacht: false, spamVerdachtGrund: null } : email));
}

/** Satz des Servers zum Anzeigen (nur als Text), sonst `null`. */
export function verdachtGrund(email: Pick<EmailItem, 'spamVerdachtGrund'>): string | null {
    const grund = email.spamVerdachtGrund?.trim();
    return grund ? grund : null;
}
