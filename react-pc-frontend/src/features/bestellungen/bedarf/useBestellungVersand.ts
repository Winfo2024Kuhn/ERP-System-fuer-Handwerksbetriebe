import { useState } from 'react';
import type { RefObject } from 'react';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { useToast } from '../../../components/ui/toast';
import { aktuellesFrontendProfil } from '../../../lib/frontendProfil';
import { htmlFuerVersand } from '../../email/mailEditorHtml';
import type { BestellAnhang } from './bedarfTypen';
import type { BestellungEmailFormular } from './useBestellungEmailFormular';

interface Optionen {
    lieferantId: number;
    lieferantName: string;
    pdfUrl: string;
    editorRef: RefObject<HTMLDivElement | null>;
    formular: BestellungEmailFormular;
    anhaenge: BestellAnhang[];
    onSuccess: () => void;
    onClose: () => void;
}

/**
 * Versand der Bestellanfrage: Bestell-PDF und zusätzliche Anhänge an
 * `POST /api/emails/send`; eine neue Empfänger-Adresse kann danach beim
 * Lieferanten gespeichert werden.
 */
export function useBestellungVersand({ lieferantId, lieferantName, pdfUrl, editorRef, formular, anhaenge, onSuccess, onClose }: Optionen) {
    const toast = useToast();
    const confirmDialog = useConfirm();
    const [sending, setSending] = useState(false);

    const adresseSpeichernFragen = async (adresse: string) => {
        const shouldSave = await confirmDialog({
            title: 'E-Mail-Adresse speichern?',
            message: `Soll die Adresse ${adresse} beim Lieferanten ${lieferantName} gespeichert werden?`,
            confirmLabel: 'Speichern',
            cancelLabel: 'Nicht speichern',
            variant: 'info',
        });
        if (!shouldSave) {
            toast.success('E-Mail versendet');
            return;
        }
        const saveRes = await fetch(`/api/lieferanten/${lieferantId}/emails`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ email: adresse }),
        });
        if (saveRes.ok) {
            toast.success('E-Mail versendet und Adresse gespeichert');
        } else {
            toast.warning('E-Mail versendet, Adresse konnte nicht gespeichert werden');
        }
    };

    const senden = async () => {
        const { showCustomRecipient, customRecipient, recipient, subject, cc, ccManual, fromAddress, body, lieferantenEmails } = formular;
        const finalRecipient = (showCustomRecipient ? customRecipient : recipient).trim();
        if (!finalRecipient) {
            toast.warning('Bitte Empfänger auswählen oder eingeben');
            return;
        }
        if (!subject.trim()) {
            toast.warning('Bitte Betreff eingeben');
            return;
        }

        setSending(true);
        try {
            const user = aktuellesFrontendProfil();
            const formData = new FormData();
            const dtoPayload = {
                // Leerer sender = Backend löst aus frontendUserId auf.
                sender: fromAddress || null,
                recipients: [finalRecipient],
                cc: (cc === 'manual' ? ccManual : cc)
                    .split(',')
                    .map(value => value.trim())
                    .filter(Boolean),
                subject: subject.trim(),
                body: htmlFuerVersand(editorRef.current?.innerHTML || body),
                direction: 'OUT',
                benutzer: user?.displayName || '',
                frontendUserId: user?.id || null,
                lieferantId,
            };
            formData.append('dto', new Blob([JSON.stringify(dtoPayload)], { type: 'application/json' }));

            const bestellungPdfRes = await fetch(pdfUrl);
            if (!bestellungPdfRes.ok) {
                throw new Error('Bestell-PDF konnte nicht geladen werden');
            }
            const bestellungPdfBlob = await bestellungPdfRes.blob();
            const safeLieferantName = (lieferantName || 'lieferant').replace(/[^a-zA-Z0-9äöüÄÖÜß]+/g, '_');
            formData.append('attachments', bestellungPdfBlob, `Bestellung_${safeLieferantName}.pdf`);
            anhaenge.forEach(a => formData.append('attachments', a.file));

            const res = await fetch('/api/emails/send', { method: 'POST', body: formData });
            if (!res.ok) throw new Error('Senden fehlgeschlagen');

            const isNewEmail = !lieferantenEmails.some(email => email.toLowerCase() === finalRecipient.toLowerCase());
            if (isNewEmail) {
                await adresseSpeichernFragen(finalRecipient);
            } else {
                toast.success('E-Mail versendet');
            }
            onSuccess();
            onClose();
        } catch (err) {
            console.error('Send error:', err);
            toast.error('Fehler beim Senden');
        } finally {
            setSending(false);
        }
    };

    return { sending, senden, zuruecksetzen: () => setSending(false) };
}
