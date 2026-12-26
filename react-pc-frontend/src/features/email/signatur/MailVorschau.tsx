import { useState } from 'react';
import { Loader2, Monitor, RefreshCw, Smartphone } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { SegmentAuswahl } from '../../../components/ui/segment-auswahl';
import { cn } from '../../../lib/utils';
import { SignaturVorschau } from './SignaturVorschau';

interface MailVorschauProps {
    /** `null` = noch nie geladen, leer = es gibt noch nichts zu zeigen. */
    html: string | null;
    laedt?: boolean;
    fehler?: boolean;
    onErneut?: () => void;
    /** Kennzeichen über der Vorschau, z. B. „Beispiel mit Max Mustermann“. */
    kennzeichen?: string;
    /** Was statt der Signatur dasteht, wenn `html` leer ist. */
    leerText?: string;
    /** Automatische Mail (Zahlungserinnerung) statt einer selbst geschriebenen. */
    automatisch?: boolean;
}

/** Ausschnitt einer E-Mail mit der Signatur darunter, wahlweise in Handybreite. */
export function MailVorschau({ html, laedt = false, fehler = false, onErneut, kennzeichen, leerText = 'Noch nichts zu sehen.', automatisch = false }: MailVorschauProps) {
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
            {fehler && (
                <div role="alert" className="flex flex-wrap items-center justify-between gap-2 border-b border-amber-200 bg-amber-50 px-4 py-2 text-sm text-slate-800">
                    Die Vorschau passt nicht zu deinen Eingaben, sie konnte nicht geladen werden.
                    <Button type="button" variant="outline" size="sm" onClick={onErneut}><RefreshCw aria-hidden="true" className="h-4 w-4" /> Erneut versuchen</Button>
                </div>
            )}
            <div className="bg-slate-100 p-4">
                <div className={cn('mx-auto rounded-lg border border-slate-200 bg-white', geraet === 'handy' ? 'max-w-[360px]' : 'max-w-full')}>
                    <div className="space-y-0.5 border-b border-slate-200 px-4 py-2 text-xs text-slate-600">
                        <p>An: erika.musterfrau@example.com</p>
                        <p>Betreff: {automatisch ? 'Zahlungserinnerung zur Rechnung RE-2026-014' : 'Ihr Angebot für das Balkongeländer'}</p>
                    </div>
                    <div className="px-4 py-4 text-sm text-slate-700">
                        <p>Guten Tag Frau Musterfrau,</p>
                        <p className="mt-2">{automatisch ? 'die Rechnung RE-2026-014 ist noch offen. Sie finden sie im Anhang.' : 'vielen Dank für Ihre Anfrage. Anbei erhalten Sie unser Angebot.'}</p>
                        <p className="mt-2">Mit freundlichen Grüßen</p>
                        <div className="mt-4 overflow-x-auto">
                            {html === null ? (
                                <div aria-hidden="true" className="space-y-2 motion-safe:animate-pulse">
                                    {['w-40', 'w-56', 'w-48', 'w-32'].map((b) => <div key={b} className={cn('h-3 rounded bg-slate-200', b)} />)}
                                </div>
                            ) : html.trim() ? <SignaturVorschau html={html} titel="Vorschau der Signatur" /> : (
                                <p className="rounded-lg border border-dashed border-slate-300 p-4 text-center text-sm text-slate-600">{leerText}</p>
                            )}
                        </div>
                    </div>
                </div>
            </div>
        </section>
    );
}
