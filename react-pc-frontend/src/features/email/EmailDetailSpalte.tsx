import { EmailThreadView } from '../../components/EmailThreadView';
import { extractEmailAddress } from '../../lib/emailAddress';
import { EmailDetailHeader, type EmailDetailHeaderProps } from './EmailDetailHeader';
import { hasFurtherRecipients, type DraftItem, type EmailItem, type EmailOrdnerWert, type ReplyMode } from './emailCenterModel';
import { SpamVerdachtHinweis } from './SpamVerdachtHinweis';
import type { EmailThreadEntry } from './thread/threadTypes';
import { useEmailVerlauf } from './useEmailVerlauf';

interface Props {
    email: EmailItem;
    /** Wo die Mail liegt; `null`, wenn unbekannt (Suche in allen Ordnern). */
    ordner: EmailOrdnerWert | null;
    /** Knöpfe im Kopf der Mail. */
    kopf: Omit<EmailDetailHeaderProps, 'email' | 'folder'>;
    entwuerfe: DraftItem[];
    istEigeneAdresse: (adresse?: string) => boolean;
    onAntworten: (email: EmailItem, antwortAufId: number, modus: ReplyMode) => void;
    onEntwurfOeffnen: (entwurf: DraftItem) => void;
    onEntwurfLoeschen: (entwurfId: number) => Promise<void>;
    onVorschau: (url: string, typ: 'image' | 'pdf', name: string) => void;
}

/** Antwort auf einen Eintrag des Verlaufs: Bezug (Projekt, Anfrage, Kunde) kommt von der gewählten Mail. */
function antwortAufEintrag(eintrag: EmailThreadEntry, email: EmailItem): EmailItem {
    const selberAbsender = extractEmailAddress(eintrag.fromAddress).toLowerCase() === extractEmailAddress(email.fromAddress).toLowerCase();
    return {
        id: eintrag.id,
        type: email.type,
        subject: eintrag.subject ?? email.subject,
        fromAddress: eintrag.fromAddress ?? email.fromAddress,
        recipient: eintrag.recipient ?? email.recipient,
        cc: eintrag.cc,
        replyToAddress: eintrag.replyToAddress,
        sentAt: eintrag.sentAt ?? email.sentAt,
        body: eintrag.snippet,
        htmlBody: eintrag.htmlBody ?? undefined,
        direction: eintrag.direction ?? email.direction,
        projektId: email.projektId,
        anfrageId: email.anfrageId,
        lieferantId: email.lieferantId,
        kundeId: email.kundeId,
        // Der Kundenname gehört nur zum Absender der gewählten Mail – nicht zu einem Lieferanten im selben Verlauf.
        kundeName: selberAbsender ? email.kundeName : undefined,
    };
}

/** Entwurf aus dem Verlauf: der bekannte aus der Entwurfsliste, sonst aus den Angaben des Verlaufs. */
function entwurfAusEintrag(eintrag: EmailThreadEntry & { draftId: number }, entwuerfe: DraftItem[], emailId: number): DraftItem {
    return entwuerfe.find(entwurf => entwurf.id === eintrag.draftId) ?? {
        id: eintrag.draftId,
        recipient: eintrag.recipient ?? undefined,
        subject: eintrag.subject ?? undefined,
        body: eintrag.htmlBody ?? undefined,
        fromAddress: eintrag.fromAddress ?? undefined,
        replyEmailId: emailId,
    };
}

/** Ordner, in denen der Hinweis „Vielleicht Spam“ keinen Sinn hat. */
const OHNE_VERDACHT_HINWEIS: ReadonlyArray<EmailOrdnerWert> = ['spam', 'trash', 'sent'];

/** Rechte Spalte mit einer geöffneten Mail: Kopf mit Aktionen, ggf. Hinweis „Vielleicht Spam“, darunter der ganze Verlauf. */
export function EmailDetailSpalte({ email, ordner, kopf, entwuerfe, istEigeneAdresse, onAntworten, onEntwurfOeffnen,
    onEntwurfLoeschen, onVorschau }: Props) {
    const { verlauf, laedt, neuLaden } = useEmailVerlauf(email.id);
    return (
        <>
            <EmailDetailHeader email={email} folder={ordner} {...kopf} />
            {!(ordner && OHNE_VERDACHT_HINWEIS.includes(ordner)) && <SpamVerdachtHinweis email={email} onEinordnen={kopf.onEinordnen} />}
            {laedt ? (
                <div data-testid="verlauf-laedt" className="flex-1 overflow-auto bg-slate-50 px-6 py-6 space-y-2" aria-busy>
                    {[false, true, false].map((rechts, i) => (
                        <div key={i} className={`flex items-end gap-2 mb-2 ${rechts ? 'flex-row-reverse' : ''}`}>
                            <div className="w-8 h-8 rounded-full bg-slate-200 motion-safe:animate-pulse shrink-0" />
                            <div className={`motion-safe:animate-pulse bg-slate-200 rounded-2xl h-16 ${rechts ? 'rounded-br-sm w-56' : 'rounded-bl-sm w-64'}`} />
                        </div>
                    ))}
                </div>
            ) : verlauf ? (
                <EmailThreadView
                    thread={verlauf}
                    onPreview={onVorschau}
                    canReplyAll={eintrag => hasFurtherRecipients(eintrag, istEigeneAdresse)}
                    onReply={(eintrag, modus) => onAntworten(antwortAufEintrag(eintrag, email), eintrag.id, modus)}
                    onOpenDraft={eintrag => {
                        if (eintrag.draftId) onEntwurfOeffnen(entwurfAusEintrag({ ...eintrag, draftId: eintrag.draftId }, entwuerfe, email.id));
                    }}
                    onDeleteDraft={entwurfId => { void onEntwurfLoeschen(entwurfId).then(neuLaden); }}
                />
            ) : (
                <div className="flex-1 overflow-auto p-6">
                    <p className="text-sm text-slate-500">Verlauf konnte nicht geladen werden.</p>
                </div>
            )}
        </>
    );
}
