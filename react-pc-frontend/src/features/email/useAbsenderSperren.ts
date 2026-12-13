import { useCallback, useLayoutEffect, useRef } from 'react';
import { useConfirm, type ConfirmOptions } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { leseFehlermeldung } from '../../lib/apiFehler';
import { extractEmailAddress } from '../../lib/emailAddress';
import type { EmailItem } from './emailCenterModel';

const EINZEL_FEHLER = 'Absender konnte nicht gesperrt werden.';

/** Je Absender (Adresse ohne Groß-/Kleinschreibung) die erste Mail – mehr Aufrufe braucht der Server nicht. */
export function eineMailJeAbsender(mails: EmailItem[]): { adresse: string; id: number }[] {
    const gesehen = new Map<string, { adresse: string; id: number }>();
    for (const mail of mails) {
        const adresse = extractEmailAddress(mail.fromAddress) || `#${mail.id}`;
        const schluessel = adresse.toLowerCase();
        if (!gesehen.has(schluessel)) gesehen.set(schluessel, { adresse, id: mail.id });
    }
    return [...gesehen.values()];
}

/** Rückfrage vor dem Sperren: Es geht nichts verloren, deshalb keine Gefahren-Rückfrage. */
export function sperrFrage(adressen: string[]): ConfirmOptions {
    const wer = adressen.length === 1 ? `von „${adressen[0]}“` : `dieser ${adressen.length} Absender`;
    return {
        title: 'Absender sperren?',
        message: `Alle E-Mails ${wer} landen ab jetzt im Spam-Ordner, auch die bereits vorhandenen. Es wird nichts gelöscht. `
            + 'E-Mails, die du einem Projekt, einer Anfrage oder einem Lieferanten zugeordnet hast, bleiben, wo sie sind.',
        confirmLabel: 'Absender sperren',
        variant: 'info',
    };
}

export const gesperrtText = (n: number) => (n === 1
    ? 'Absender gesperrt. Seine E-Mails liegen jetzt im Spam-Ordner.'
    : `${n} Absender gesperrt. Ihre E-Mails liegen jetzt im Spam-Ordner.`);

/**
 * „Absender sperren“ im E-Mail-Center (`POST /api/emails/{id}/block-sender`). Der Server löscht nichts:
 * Bestehende und künftige Mails des Absenders landen im Spam-Ordner, zugeordnete bleiben, wo sie sind.
 * Danach meldet `fertig`, dass Liste und Zähler neu geladen werden sollen – auch nach einem Teilfehler.
 */
export function useAbsenderSperren({ fertig }: { fertig: () => void }) {
    const confirm = useConfirm();
    const toast = useToast();
    const fertigRef = useRef(fertig);
    useLayoutEffect(() => { fertigRef.current = fertig; });

    const sperren = useCallback(async (mails: EmailItem[]) => {
        const absender = eineMailJeAbsender(mails);
        if (absender.length === 0) return;
        if (!await confirm(sperrFrage(absender.map(eintrag => eintrag.adresse)))) return;

        let gesperrt = 0;
        let grund: string | null = null;
        for (const { id } of absender) {
            try {
                const res = await fetch(`/api/emails/${id}/block-sender`, { method: 'POST' });
                if (res.ok) gesperrt++;
                else grund ??= await leseFehlermeldung(res, EINZEL_FEHLER);
            } catch {
                grund ??= EINZEL_FEHLER;
            }
        }
        const fehlgeschlagen = absender.length - gesperrt;
        if (gesperrt > 0) toast.success(gesperrtText(gesperrt));
        if (fehlgeschlagen > 0) {
            toast.error(absender.length === 1 ? (grund ?? EINZEL_FEHLER)
                : `${fehlgeschlagen} von ${absender.length} Absendern konnte${fehlgeschlagen === 1 ? '' : 'n'} nicht gesperrt werden.`);
        }
        fertigRef.current();
    }, [confirm, toast]);

    return { sperren };
}
