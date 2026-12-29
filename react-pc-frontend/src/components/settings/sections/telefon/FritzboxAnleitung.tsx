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

/** Zugeklappt stehen beide Anleitungen nebeneinander, aufgeklappt braucht eine die ganze Zeile. */
const OFFEN_VOLLE_BREITE = 'has-[[aria-expanded=true]]:w-full';

/** Was vorher in der FRITZ!Box selbst einzustellen ist. Offen, solange nichts eingerichtet ist. */
export function FritzboxAnleitung({ startOffen }: { startOffen: boolean }) {
    return (
        <Aufklappbar titel="So richtest du die FRITZ!Box ein" startOffen={startOffen} className={OFFEN_VOLLE_BREITE}>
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

/** Für Betriebe mit einem anderen Router. Bleibt immer auffindbar, auch wenn die Anbindung schon läuft. */
export function AndererRouterHinweis() {
    return (
        <Aufklappbar titel="Keine FRITZ!Box als Router?" className={OFFEN_VOLLE_BREITE}>
            <div className="space-y-2 rounded-lg border border-slate-200 bg-slate-50 p-4 text-sm text-slate-600">
                <p>
                    Du kannst eine FRITZ!Box hinter deinen Router hängen und nur zum Telefonieren nutzen.
                    Dafür brauchst du die Telefonie-Zugangsdaten von deinem Anbieter.
                </p>
                <p>
                    Stell die Box so ein, dass sie den Internetzugang deines Routers mitbenutzt (Betriebsart „IP-Client“),
                    und gib ihr eine feste IP-Adresse. Sonst hat sie ein eigenes Netz und das ERP erreicht sie nicht.
                    Trag die Adresse unten bei „Adresse der FRITZ!Box“ ein, z. B. <Code>192.168.1.20</Code>.
                </p>
                <p>
                    Im Docker-Paket muss dieselbe Adresse in der <Code>.env</Code> im ERP-Ordner stehen:{' '}
                    <Code>NETZSPERRE_AUSNAHMEN=192.168.1.20:49000,192.168.1.20:1012</Code>. Weitere Ausnahmen, die dort schon
                    stehen, mit Komma getrennt behalten. Danach im selben Ordner <Code>docker compose up -d netzsperre</Code>.
                </p>
                <p>Ohne FRITZ!Box bleibt nur die Telefon-Anbindung aus. Alles andere funktioniert normal.</p>
            </div>
        </Aufklappbar>
    );
}

function Code({ children }: { children: string }) {
    return <code className="inline-block max-w-full rounded bg-white px-1 font-mono text-xs ring-1 ring-slate-200 [overflow-wrap:anywhere]">{children}</code>;
}
