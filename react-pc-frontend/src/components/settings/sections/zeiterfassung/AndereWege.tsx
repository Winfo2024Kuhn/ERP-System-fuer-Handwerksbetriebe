import type { ReactNode } from 'react';
import { AlertTriangle, CheckCircle } from 'lucide-react';

const LISTE = 'mt-2 list-inside list-decimal space-y-1 text-sm text-slate-700';
const CODE = 'rounded bg-slate-100 px-1 [overflow-wrap:anywhere]';

/** Anleitung für Betriebe, die Tailscale nicht nutzen: Portweiterleitung oder Cloudflare Tunnel. */
export function AndereWege() {
    return (
        <div className="space-y-3">
            <p className="text-sm text-slate-700">
                Wer Tailscale nicht nutzen möchte, kann den Server auch anders von außen erreichbar machen. Das braucht mehr Einrichtung:
            </p>
            <div className="grid gap-3 xl:grid-cols-2">
                <Weg titel="FritzBox Portweiterleitung + DynDNS" text="Hast du eine FritzBox, kannst du den Server direkt über das Internet erreichbar machen.">
                    <p className="mt-2 flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">
                        <AlertTriangle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />
                        Der Server ist direkt im Internet erreichbar. Das ERP ist über Anmeldung und Rechte geschützt,
                        die Zeiterfassung über den persönlichen Anmelde-Code.
                    </p>
                    <ol className={LISTE}>
                        <li>FritzBox → Internet → MyFRITZ!-Konto einrichten</li>
                        <li>FritzBox → Internet → Freigaben → Portfreigabe hinzufügen</li>
                        <li>Port 8080 (TCP) auf den Server-PC weiterleiten</li>
                        <li>Die URL wird dann z.B.: <code className={CODE}>http://meinefirma.myfritz.net:8080/zeiterfassung</code></li>
                    </ol>
                </Weg>
                <Weg titel="Cloudflare Tunnel (professionell)" text="Cloudflare Tunnel macht den Server sicher über eine eigene Domain erreichbar, ohne offene Ports.">
                    <ol className={LISTE}>
                        <li>
                            Kostenlos auf{' '}
                            <a href="https://dash.cloudflare.com/" target="_blank" rel="noopener noreferrer" className="text-rose-700 underline">cloudflare.com</a>{' '}
                            registrieren
                        </li>
                        <li>Domain hinzufügen (z.B. meinefirma.de) oder kostenlose Subdomain nutzen</li>
                        <li><code className={CODE}>cloudflared tunnel</code> auf dem Server installieren</li>
                        <li>Tunnel konfigurieren: <code className={CODE}>cloudflared tunnel --url http://localhost:8080</code></li>
                    </ol>
                    <p className="mt-2 flex items-start gap-2 text-sm text-emerald-700">
                        <CheckCircle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />
                        HTTPS automatisch, keine offenen Ports, DDoS-Schutz, kostenlos
                    </p>
                </Weg>
            </div>
        </div>
    );
}

function Weg({ titel, text, children }: { titel: string; text: string; children: ReactNode }) {
    return (
        <section aria-label={titel} className="rounded-lg border border-slate-200 p-4">
            <h4 className="font-semibold text-slate-900">{titel}</h4>
            <p className="mt-1 text-sm text-slate-600">{text}</p>
            {children}
        </section>
    );
}
