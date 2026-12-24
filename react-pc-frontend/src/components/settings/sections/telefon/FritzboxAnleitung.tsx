import type { ReactNode } from 'react';
import { Aufklappbar } from '../../../ui/aufklappbar';

const SCHRITTE: ReactNode[] = [
    <>
        In der FRITZ!Box unter <strong className="text-slate-900">System → FRITZ!Box-Benutzer</strong> einen Benutzer anlegen, z. B. <Code>erp</Code>.
        Rechte: <strong className="text-slate-900">Sprachnachrichten, Faxnachrichten, FRITZ!App Fon und Anrufliste</strong>.
    </>,
    <>
        Unter <strong className="text-slate-900">Heimnetz → Netzwerk → Netzwerkeinstellungen</strong> den Punkt
        „Zugriff für Anwendungen zulassen“ einschalten.
    </>,
    <>
        Für das Anruf-Fenster einmal an einem Telefon <Code>#96*5*</Code> wählen.
        Das schaltet den Anrufmonitor der FRITZ!Box ein.
    </>,
];

/** Was vorher in der FRITZ!Box selbst einzustellen ist. Offen, solange nichts eingerichtet ist. */
export function FritzboxAnleitung({ startOffen }: { startOffen: boolean }) {
    return (
        <Aufklappbar titel="So richtest du die FRITZ!Box ein" startOffen={startOffen}>
            <ol className="grid gap-4 rounded-lg border border-slate-200 bg-slate-50 p-4 text-sm text-slate-600 xl:grid-cols-3">
                {SCHRITTE.map((schritt, i) => (
                    <li key={i} className="flex gap-3">
                        <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-rose-100 text-xs font-bold text-rose-700">{i + 1}</span>
                        <span className="min-w-0">{schritt}</span>
                    </li>
                ))}
            </ol>
        </Aufklappbar>
    );
}

function Code({ children }: { children: string }) {
    return <code className="rounded bg-white px-1 font-mono text-xs ring-1 ring-slate-200">{children}</code>;
}
