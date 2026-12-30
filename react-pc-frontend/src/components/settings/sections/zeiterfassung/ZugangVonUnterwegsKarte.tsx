import type { ReactNode } from 'react';
import { AlertTriangle, Globe } from 'lucide-react';
import { KartenFuss } from '../../../themen/KartenFuss';
import { AuswahlKarten } from '../../../ui/auswahl-karten';
import { EinstellungsKarte } from '../../EinstellungsKarte';
import type { Einstellung } from '../../useEinstellung';
import { useEntwurf } from '../../useEntwurf';
import { zeiterfassungApi, type ZugangStand } from './zeiterfassungApi';

function wann(iso: string): string {
    return new Date(iso).toLocaleString('de-DE', { dateStyle: 'short', timeStyle: 'short' });
}

function Befehl({ children }: { children: ReactNode }) {
    return <code className="inline-block max-w-full rounded bg-slate-100 px-1.5 font-mono text-slate-800 [overflow-wrap:anywhere]">{children}</code>;
}

/**
 * Wie kommen die Handys der Mitarbeiter von unterwegs an die Zeiterfassung?
 *
 * <p>Entweder mit der Tailscale-App (privates Firmennetz, Standard) oder über
 * Tailscale Funnel ohne App aus dem Internet. Den Funnel schaltet man am Server
 * ein; dieser Schalter entscheidet, ob das ERP solche Anfragen annimmt. Ist er
 * aus, weist das ERP jede Funnel-Anfrage ab.</p>
 */
export function ZugangVonUnterwegsKarte({ einstellung, onSaved }: { einstellung: Einstellung<ZugangStand>; onSaved?: () => void }) {
    const { wert, geaendert, speichert, aendern, speichern } = useEntwurf(einstellung, {
        onSaved, gleich: (a, b) => a.funnelFreigegeben === b.funnelFreigegeben,
    });
    const stand = einstellung.wert;
    const funnel = wert?.funnelFreigegeben === true;
    // Am Server läuft ein Funnel, den hier keiner freigegeben hat.
    const fremderFunnel = !!stand && !stand.funnelFreigegeben && !!stand.letzteFunnelAnfrage && stand.letzteFunnelAnfrageAbgewiesen;

    const sichern = () => speichern((neu) => zeiterfassungApi.speichereZugang(neu.funnelFreigegeben), {
        erfolg: (neu) => neu.funnelFreigegeben ? 'Zeiterfassung über Tailscale Funnel freigegeben.' : 'Gespeichert: Die Mitarbeiter nutzen die Tailscale-App.',
        fehler: 'Speichern fehlgeschlagen.',
    });

    return (
        <EinstellungsKarte
            icon={<Globe aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            titel="Zugang von unterwegs"
            satz="Wie kommen die Handys der Mitarbeiter auf der Baustelle an die Zeiterfassung?"
            stand={einstellung}
            speichert={speichert}
            fuss={<KartenFuss geaendert={geaendert} speichert={speichert} onSpeichern={() => void sichern()} was="dem Zugang von unterwegs" />}
        >
            {fremderFunnel && (
                <p className="flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-800">
                    <AlertTriangle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />
                    <span>
                        Am Server läuft ein Funnel, der hier nicht freigegeben ist. Das ERP weist ihn ab. Ausschalten am
                        Server: <Befehl>tailscale serve --bg 8080</Befehl>
                    </span>
                </p>
            )}
            <AuswahlKarten
                beschriftung="Zugang von unterwegs"
                wert={funnel ? 'funnel' : 'app'}
                onChange={(weg) => { if (stand) aendern({ ...stand, funnelFreigegeben: weg === 'funnel' }); }}
                optionen={[
                    { wert: 'app', titel: 'Mit der Tailscale-App', zusatz: 'Empfohlen', text: 'Jedes Handy bekommt die Tailscale-App und ist damit im privaten Firmennetz. Das ERP bleibt komplett privat.' },
                    { wert: 'funnel', titel: 'Über Tailscale Funnel freigeben', text: 'Die Zeiterfassung ist ohne App aus dem Internet erreichbar. Der Rest des ERP bleibt gesperrt.' },
                ]}
            />
            {funnel ? <FunnelSchritte /> : <AppSchritte />}
            <div className="flex flex-wrap items-baseline justify-between gap-x-6 gap-y-2">
                {funnel && (
                    <p className="text-sm text-slate-700">
                        Zurück zur App-Lösung: am Server <Befehl>tailscale serve --bg 8080</Befehl>, dann hier umstellen.
                    </p>
                )}
                <p className="text-xs text-slate-500">
                    Letzte Anfrage über Funnel:{' '}
                    {stand?.letzteFunnelAnfrage
                        ? `${wann(stand.letzteFunnelAnfrage)}, ${stand.letzteFunnelAnfrageAbgewiesen ? 'abgewiesen' : 'angenommen'}`
                        : 'keine seit dem Start des ERP'}
                </p>
            </div>
        </EinstellungsKarte>
    );
}

const SCHRITTE = 'list-inside list-decimal space-y-1 rounded-lg border border-slate-200 bg-slate-50 px-4 py-3 text-sm text-slate-700';

function AppSchritte() {
    return (
        <ol className={SCHRITTE}>
            <li>Tailscale-App auf dem Handy installieren (App Store bzw. Google Play).</li>
            <li>Mit dem Firmen-Konto anmelden oder in der Tailscale-Verwaltung einladen lassen.</li>
            <li>Zeiterfassung öffnen: <Befehl>{`${window.location.origin}/zeiterfassung`}</Befehl> und den QR-Code scannen.</li>
        </ol>
    );
}

/** Kurzfassung von docs/INSTALLATION.md, Variante 1b. Die Funnel-Adresse kennt nur Tailscale, deshalb steht hier keine aus dem Browser. */
function FunnelSchritte() {
    return (
        <ol className={SCHRITTE}>
            <li>Zuerst alle Handys abgleichen lassen. Noch nicht übertragene Buchungen gehören zur alten Adresse.</li>
            <li>
                Tailscale am Server installieren und mit dem Firmenkonto anmelden. In der Tailscale-Verwaltung unter „DNS“
                MagicDNS und HTTPS Certificates einschalten.
            </li>
            <li>
                Am Server einmal in der Eingabeaufforderung (als Administrator): <Befehl>tailscale funnel --bg 8080</Befehl>{' '}
                (bei geändertem <Befehl>APP_PORT</Befehl> dessen Wert). Beim ersten Mal führt Tailscale durch das Einschalten
                von Funnel. <Befehl>tailscale funnel status</Befehl> zeigt danach die Adresse.
            </li>
            <li>Hier „Über Tailscale Funnel freigeben“ wählen und speichern.</li>
            <li>
                Im Docker-Paket in der <Befehl>.env</Befehl> im ERP-Ordner eintragen: <Befehl>APP_ADRESSE=127.0.0.1</Befehl>,{' '}
                <Befehl>LOKALER_PROXY=ja</Befehl> und die Adresse für die QR-Codes, ohne /zeiterfassung am Ende:{' '}
                <Befehl>{'ZEITERFASSUNG_URL=https://<rechnername>.<tailnet>.ts.net'}</Befehl>. Danach im selben
                Ordner <Befehl>docker compose up -d app</Befehl>. Andere Büro-PCs erreichen das ERP ab dann nur noch über Tailscale.
                {' '}Ohne Docker: die Adresse als <Befehl>zeiterfassung.base-url</Befehl> in
                {' '}<Befehl>application-local.properties</Befehl> eintragen und das ERP neu starten.
            </li>
            <li>
                Testen: Am Handy <strong>ohne WLAN und ohne Tailscale</strong> den QR-Code neu scannen. Die Zeiterfassung muss sich öffnen.
            </li>
        </ol>
    );
}
