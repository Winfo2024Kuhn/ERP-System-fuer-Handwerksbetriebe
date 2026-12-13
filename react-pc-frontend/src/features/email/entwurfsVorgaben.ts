import { escapeHtml } from '../../lib/emailAddress';
import { buildForwardSubject, buildReplyAddressing, buildReplySubject, getSenderName,
    type DraftItem, type EmailItem, type ReplyMode } from './emailCenterModel';
import { zitatHtml, zitatKopf, zitatKopfDatum } from './zitat';

export interface EntwurfsVorgaben {
    empfaenger: string;
    cc?: string[];
    betreff: string;
    text?: string;
    /** Zitat unter Leerzeile und Signatur (Antwort bzw. Weiterleitung). */
    zitat?: string;
}

interface Quelle {
    entwurf?: DraftItem | null;
    antwortAuf?: EmailItem | null;
    weiterleiten?: EmailItem | null;
    modus: ReplyMode;
    eigeneAdresse: (adresse?: string) => boolean;
}

/**
 * Was das Schreibformular vorbelegt: aus einem Entwurf, als Antwort (Empfänger nie die eigene Adresse, bei
 * „Allen antworten“ auch An/CC) oder als Weiterleitung (Empfänger leer). Kopfzeilen werden maskiert.
 */
export function entwurfsVorgaben({ entwurf, antwortAuf, weiterleiten, modus, eigeneAdresse }: Quelle): EntwurfsVorgaben {
    const vorgaben: EntwurfsVorgaben = { empfaenger: entwurf?.recipient || '', cc: undefined, betreff: entwurf?.subject || '',
        text: entwurf?.body, zitat: undefined };

    if (weiterleiten) {
        vorgaben.betreff = buildForwardSubject(weiterleiten.subject);
        vorgaben.zitat = `<div class="email-quote" style="border-top:1px solid #e2e8f0;padding-top:1rem;margin-top:1rem;color:#64748b">
                    <p style="font-size:0.8125rem;color:#94a3b8;margin-bottom:0.5rem">---------- Weitergeleitete Nachricht ----------<br/>
                    Von: ${escapeHtml(getSenderName(weiterleiten))} &lt;${escapeHtml(weiterleiten.fromAddress || '')}&gt;<br/>
                    Datum: ${escapeHtml(zitatKopfDatum(weiterleiten.sentAt))}<br/>
                    Betreff: ${escapeHtml(weiterleiten.subject || '')}<br/>
                    An: ${escapeHtml(weiterleiten.recipient || '')}</p>
                    ${zitatHtml(weiterleiten.htmlBody || weiterleiten.body)}
                </div>`;
    } else if (antwortAuf) {
        const aufEigene = antwortAuf.direction === 'OUT' || eigeneAdresse(antwortAuf.fromAddress);
        const adressen = buildReplyAddressing(antwortAuf, modus, eigeneAdresse);
        vorgaben.empfaenger = adressen.to;
        vorgaben.cc = adressen.cc;
        vorgaben.betreff = buildReplySubject(antwortAuf.subject);
        // Steht in der Mail an den Kunden, deshalb förmlich.
        const kopf = aufEigene
            ? zitatKopf(antwortAuf.sentAt, 'Sie', 'schrieben', adressen.to ? `an ${adressen.to}` : undefined)
            : zitatKopf(antwortAuf.sentAt, getSenderName(antwortAuf), 'schrieb');
        vorgaben.zitat = `<div class="email-quote" style="border-left:3px solid #e2e8f0;padding-left:1rem;color:#64748b;margin-top:0.5rem">
                    <p style="font-size:0.8125rem;color:#94a3b8;margin-bottom:0.5rem">${escapeHtml(kopf)}</p>
                    ${zitatHtml(antwortAuf.htmlBody || antwortAuf.body)}
                </div>`;
    }
    return vorgaben;
}
