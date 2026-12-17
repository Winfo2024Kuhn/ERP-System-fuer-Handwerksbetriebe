import { useState } from 'react';

const MAX_EMAILS = 5;

/** Eine E-Mail-Zeile im Formular; `id` ist der stabile React-Schlüssel beim Entfernen. */
export interface EmailZeile {
    id: number;
    wert: string;
}

let naechsteEmailId = 0;
const emailZeile = (wert: string): EmailZeile => ({ id: ++naechsteEmailId, wert });

function startZeilen(adressen: string[] | undefined): EmailZeile[] {
    return (adressen?.length ? adressen : ['']).map(emailZeile);
}

/** E-Mail-Adressen im Kundenformular: höchstens fünf Zeilen, mindestens eine (leere). */
export function useKundenEmailZeilen(start: string[] | undefined) {
    const [emailZeilen, setEmails] = useState<EmailZeile[]>(() => startZeilen(start));

    return {
        emailZeilen,
        emails: emailZeilen.map(z => z.wert),
        maxEmails: MAX_EMAILS,
        emailsZuruecksetzen: (adressen: string[] | undefined) => setEmails(startZeilen(adressen)),
        emailAendern: (index: number, value: string) =>
            setEmails(prev => prev.map((zeile, i) => i === index ? { ...zeile, wert: value } : zeile)),
        emailHinzufuegen: () => setEmails(prev => (prev.length < MAX_EMAILS ? [...prev, emailZeile('')] : prev)),
        emailEntfernen: (index: number) => setEmails(prev => {
            const next = prev.filter((_, i) => i !== index);
            return next.length === 0 ? [emailZeile('')] : next;
        }),
    };
}
