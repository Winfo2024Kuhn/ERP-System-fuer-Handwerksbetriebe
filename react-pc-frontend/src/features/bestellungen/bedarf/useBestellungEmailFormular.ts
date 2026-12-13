import { useCallback, useEffect, useState } from 'react';
import type { RefObject } from 'react';
import { useToast } from '../../../components/ui/toast';
import { aktuellesFrontendProfil } from '../../../lib/frontendProfil';
import { ladeStandardSignatur, setzeEditorHtml } from '../../email/mailEditorHtml';

interface Optionen {
    isOpen: boolean;
    lieferantId: number;
    lieferantName: string;
    editorRef: RefObject<HTMLDivElement | null>;
}

/**
 * Felder des Bestell-Dialogs (Empfänger, CC, Von, Betreff, Nachricht) und das
 * Laden beim Öffnen: Adressen des Lieferanten, Absender-Adressen, Signatur.
 */
export function useBestellungEmailFormular({ isOpen, lieferantId, lieferantName, editorRef }: Optionen) {
    const toast = useToast();
    const [lieferantenEmails, setLieferantenEmails] = useState<string[]>([]);
    const [recipient, setRecipient] = useState('');
    const [customRecipient, setCustomRecipient] = useState('');
    const [showCustomRecipient, setShowCustomRecipient] = useState(false);
    const [cc, setCc] = useState('');
    const [ccManual, setCcManual] = useState('');
    const [fromAddress, setFromAddress] = useState('');
    const [fromAddresses, setFromAddresses] = useState<string[]>([]);
    const [subject, setSubject] = useState('');
    const [body, setBody] = useState('');
    const [signature, setSignature] = useState('');

    const loadSignature = useCallback(() => ladeStandardSignatur(aktuellesFrontendProfil()?.id), []);

    /** Formular für einen (neu) geöffneten Dialog leeren. */
    const zuruecksetzen = (name: string) => {
        setSubject(`Bestellanfrage: ${name}`);
        setShowCustomRecipient(false);
        setCustomRecipient('');
        setCc('');
        setCcManual('');
        setLieferantenEmails([]);
        setRecipient('');
    };

    useEffect(() => {
        if (!isOpen) return;

        // Lieferanten-spezifische E-Mails laden
        fetch(`/api/lieferanten/${lieferantId}`)
            .then(async res => {
                if (!res.ok) {
                    throw new Error('Lieferant konnte nicht geladen werden');
                }
                return res.json();
            })
            .then(data => {
                const emails = Array.isArray(data?.kundenEmails)
                    ? data.kundenEmails.filter((value: unknown) => typeof value === 'string' && value.trim().length > 0)
                    : [];
                setLieferantenEmails(emails);
                if (emails.length > 0) {
                    setRecipient(emails[0]);
                    setShowCustomRecipient(false);
                } else {
                    setShowCustomRecipient(true);
                }
            })
            .catch((error) => {
                console.error(error);
                setShowCustomRecipient(true);
                toast.error('E-Mail-Adressen des Lieferanten konnten nicht geladen werden. Bitte die Adresse selbst eingeben.');
            });

        // Absender-Adressen laden – User-Adresse steht durch frontendUserId
        // an erster Stelle und wird damit als Default übernommen.
        const profil = aktuellesFrontendProfil();
        const addressesUrl = profil?.id
            ? `/api/email/from-addresses?frontendUserId=${profil.id}`
            : '/api/email/from-addresses';
        fetch(addressesUrl)
            .then(res => {
                if (!res.ok) throw new Error(`HTTP ${res.status}`);
                return res.json();
            })
            .then(data => {
                const addresses = Array.isArray(data) ? data : [];
                setFromAddresses(addresses);
                if (addresses.length > 0) setFromAddress(addresses[0]);
            })
            .catch((error) => {
                console.error(error);
                toast.error('Absender-Adressen konnten nicht geladen werden.');
            });

        // Signatur laden und Nachricht vorbelegen
        loadSignature().then(sig => {
            setSignature(sig);
            const initialBody = `<p>Sehr geehrte Damen und Herren,</p><p><br></p><p>bitte erstellen Sie uns ein Angebot für die angehängten Positionen.</p><p><br></p>${sig}`;
            setBody(setzeEditorHtml(editorRef.current, initialBody));
        });
    }, [isOpen, lieferantId, lieferantName, loadSignature, editorRef, toast]);

    return {
        lieferantenEmails, recipient, setRecipient, customRecipient, setCustomRecipient,
        showCustomRecipient, setShowCustomRecipient, cc, setCc, ccManual, setCcManual,
        fromAddress, setFromAddress, fromAddresses, subject, setSubject, body, setBody,
        signature, zuruecksetzen,
    };
}

export type BestellungEmailFormular = ReturnType<typeof useBestellungEmailFormular>;
