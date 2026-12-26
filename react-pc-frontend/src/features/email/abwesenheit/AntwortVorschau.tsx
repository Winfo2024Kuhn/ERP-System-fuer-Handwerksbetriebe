import { useMemo } from 'react';
import { sanitizeHtml } from '../../../lib/htmlSanitizer';
import { formatIsoDatumDe } from '../../../lib/urlaubstage';
import { MailRahmen } from '../gemeinsam/MailRahmen';
import { SignaturVorschau } from '../signatur/SignaturVorschau';
import { betreffVorschau, vorschauHtml } from './platzhalter';

export interface Absender {
    name: string;
    adresse: string;
}

interface AntwortVorschauProps {
    absender: Absender;
    antwort: { von: string; bis: string; betreff: string; nachricht: string; signaturAnhaengen: boolean };
    signaturHtml: string | null;
}

const BEISPIEL_BETREFF = 'Frage zum Termin';

/** Die automatische Antwort, wie sie beim Kunden ankommt: echte Daten, Text und Signatur. Geht beim Tippen mit. */
export function AntwortVorschau({ absender, antwort, signaturHtml }: AntwortVorschauProps) {
    const { von, bis, betreff, nachricht, signaturAnhaengen } = antwort;
    const werte = { start: von && formatIsoDatumDe(von), ende: bis && formatIsoDatumDe(bis) };
    const text = useMemo(() => sanitizeHtml(vorschauHtml(nachricht, { start: werte.start, ende: werte.ende })), [nachricht, werte.start, werte.ende]);
    return (
        <MailRahmen
            kennzeichen="So kommt sie beim Kunden an"
            kopf={
                <div className="space-y-2 py-1">
                    <p className="text-base font-semibold text-slate-900 [overflow-wrap:anywhere]">{betreffVorschau(betreff, werte, BEISPIEL_BETREFF)}</p>
                    <div className="flex items-center gap-3">
                        <span aria-hidden="true" className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-slate-200 text-sm font-semibold text-slate-700">{absender.name.trim().charAt(0).toUpperCase() || '@'}</span>
                        <div className="min-w-0 text-sm [overflow-wrap:anywhere]">
                            <p className="text-slate-900"><span className="font-medium">{absender.name}</span> <span className="text-slate-600">{absender.adresse}</span></p>
                            <p className="text-slate-600">an erika.musterfrau@example.com</p>
                        </div>
                    </div>
                </div>
            }
        >
            <div className="mail-text-feld [overflow-wrap:anywhere] [&_p]:my-2" dangerouslySetInnerHTML={{ __html: text }} />
            {signaturAnhaengen && signaturHtml && <div className="mt-4 overflow-x-auto"><SignaturVorschau html={signaturHtml} titel="Signatur unter der Antwort" /></div>}
        </MailRahmen>
    );
}
