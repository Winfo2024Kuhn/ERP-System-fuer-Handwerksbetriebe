import { useState, type ReactNode } from 'react';
import { Loader2, Monitor, Smartphone } from 'lucide-react';
import { SegmentAuswahl } from '../../../components/ui/segment-auswahl';
import { cn } from '../../../lib/utils';

interface MailRahmenProps {
    /** Kennzeichen über der Vorschau, z. B. „Beispiel mit Max Mustermann“. */
    kennzeichen?: string;
    laedt?: boolean;
    /** Leiste zwischen Titel und Mail, z. B. eine Fehlermeldung. */
    meldung?: ReactNode;
    /** Absender, Empfänger und Betreff. */
    kopf: ReactNode;
    /** Text der Mail samt Signatur. */
    children: ReactNode;
}

/** Rahmen jeder Mail-Vorschau: eine E-Mail, wahlweise in Handybreite. */
export function MailRahmen({ kennzeichen, laedt = false, meldung, kopf, children }: MailRahmenProps) {
    const [geraet, setGeraet] = useState('computer');
    return (
        <section aria-label="Vorschau" className="overflow-hidden rounded-lg border border-slate-200 bg-white shadow-sm">
            <div className="flex min-h-14 flex-wrap items-center justify-between gap-2 border-b border-slate-200 px-4 py-2">
                <div className="flex min-w-0 items-center gap-2">
                    <h3 className="text-sm font-semibold text-slate-900">Vorschau</h3>
                    {kennzeichen && <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs text-slate-700">{kennzeichen}</span>}
                    {laedt && <Loader2 role="status" aria-label="Vorschau wird geladen" className="h-4 w-4 shrink-0 text-slate-500 motion-safe:animate-spin" />}
                </div>
                <SegmentAuswahl beschriftung="Vorschau ansehen als" wert={geraet} onChange={setGeraet}
                    optionen={[{ wert: 'computer', text: 'Computer', symbol: Monitor }, { wert: 'handy', text: 'Handy', symbol: Smartphone }]} />
            </div>
            {meldung}
            <div className="bg-slate-100 p-4">
                <div className={cn('mx-auto rounded-lg border border-slate-200 bg-white', geraet === 'handy' ? 'max-w-[360px]' : 'max-w-full')}>
                    <div className="border-b border-slate-200 px-4 py-2">{kopf}</div>
                    <div className="px-4 py-4 text-sm text-slate-700">{children}</div>
                </div>
            </div>
        </section>
    );
}
