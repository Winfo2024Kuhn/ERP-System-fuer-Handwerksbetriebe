import { Mail } from 'lucide-react';
import type { EmailItem } from './emailCenterModel';

/** Was beim Ziehen einer Mail auf die Ordnerleiste unter dem Mauszeiger hängt. */
export function EmailZiehVorschau({ email, anzahl }: { email: EmailItem; anzahl: number }) {
    return (
        <div className="bg-white rounded-xl shadow-2xl border-2 border-rose-300 px-4 py-3 flex items-center gap-3 rotate-[-2deg] min-w-[240px] max-w-[320px] pointer-events-none">
            <div className="w-9 h-9 rounded-lg bg-rose-600 flex items-center justify-center shadow-sm flex-shrink-0">
                <Mail className="w-4 h-4 text-white" aria-hidden />
            </div>
            <div className="flex-1 min-w-0">
                {anzahl > 1 ? (
                    <>
                        <p className="text-sm font-bold text-rose-700">{anzahl} E-Mails</p>
                        <p className="text-xs text-slate-500 truncate">werden verschoben …</p>
                    </>
                ) : (
                    <>
                        <p className="text-sm font-semibold text-slate-900 truncate">{email.subject || '(Kein Betreff)'}</p>
                        <p className="text-xs text-slate-500 truncate">{email.fromAddress}</p>
                    </>
                )}
            </div>
        </div>
    );
}
