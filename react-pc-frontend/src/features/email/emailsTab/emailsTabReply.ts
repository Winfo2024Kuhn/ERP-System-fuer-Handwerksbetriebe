import { escapeHtml, extractDisplayName, extractEmailAddress } from '../../../lib/emailAddress';
import { buildReplyAddressing } from '../emailCenterModel';
import type { GenericEmail } from './emailsTabTypes';
import { zitatHtml, zitatKopf } from '../zitat';

/**
 * Zitat der Mail, auf die geantwortet wird („Am … schrieb …:“ plus Text).
 * Bereinigt wird über `zitatHtml` (gemeinsam mit dem E-Mail-Center).
 */
export function buildReplyQuote(email: GenericEmail | null): string | undefined {
    if (!email) return undefined;
    const senderName = extractDisplayName(email.fromAddress || email.from || email.sender);
    const cleanBody = zitatHtml(email.bodyHtml || email.body);
    return `<div class="email-quote" style="border-left:3px solid #e2e8f0;padding-left:1rem;color:#64748b;margin-top:0.5rem">
            <p style="font-size:0.8125rem;color:#94a3b8;margin-bottom:0.5rem">${escapeHtml(zitatKopf(email.sentAt, senderName, 'schrieb'))}</p>
            ${cleanBody}
        </div>`;
}

/** Empfänger der Antwort; auf eine eigene gesendete Mail geht sie an deren Empfänger. */
export function buildReplyRecipient(email: GenericEmail | null): string {
    if (!email) return '';
    const fromAddress = email.fromAddress || email.from || email.sender || '';
    // Auf eine eigene gesendete Mail antworten heißt: an deren Empfänger, nie an uns selbst.
    const ownSender = email.direction === 'OUT' ? extractEmailAddress(fromAddress).toLowerCase() : '';
    return buildReplyAddressing({
        direction: email.direction ?? 'IN',
        fromAddress,
        replyToAddress: email.replyToAddress,
        recipient: email.recipient || email.to || email.recipients?.join(', '),
        cc: email.cc,
    }, 'reply', address => !!ownSender && address === ownSender).to;
}

/** Betreff der Antwort: „AW: “ davor, außer er beginnt schon mit AW: oder RE:. */
export function buildReplySubject(email: GenericEmail | null): string {
    if (!email?.subject) return 'AW: ';
    return /^(\s*)(aw|re):\s*/i.test(email.subject) ? email.subject : `AW: ${email.subject}`;
}
