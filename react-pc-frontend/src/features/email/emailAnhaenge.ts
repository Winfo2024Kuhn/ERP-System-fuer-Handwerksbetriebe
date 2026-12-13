import type { EmailAttachment, EmailItem } from './emailCenterModel';

const regexSicher = (text: string) => text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
export const anhangName = (anhang: EmailAttachment) => anhang.originalFilename || anhang.filename || anhang.storedFilename || '';

/** Ist der Anhang ins HTML eingebettet (inline, per Content-ID oder per Dateiname im cid:-Verweis)? */
function istEingebettet(anhang: EmailAttachment, html: string): boolean {
    if (anhang.inline) return true;
    if (anhang.contentId && new RegExp(`cid:${regexSicher(anhang.contentId.replace(/[<>]/g, ''))}`, 'i').test(html)) return true;
    const name = anhangName(anhang);
    return !!name && new RegExp(`cid:${regexSicher(name.replace(/\.[^.]+$/, ''))}`, 'i').test(html);
}

/** Anhänge, die als eigene Datei erscheinen – eingebettete Bilder gehören zum Text. */
export function sichtbareAnhaenge(email: EmailItem | null): EmailAttachment[] {
    if (!email) return [];
    const html = email.htmlBody || '';
    return (email.attachments || []).filter(anhang => anhang.id == null || !istEingebettet(anhang, html));
}
