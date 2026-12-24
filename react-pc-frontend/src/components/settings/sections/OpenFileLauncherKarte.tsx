import { useState, type ComponentProps, type ReactNode } from 'react';
import { AlertTriangle, Download, Info, Laptop, Loader2, Monitor, MousePointerClick, Terminal } from 'lucide-react';
import { Button } from '../../ui/button';
import { useToast } from '../../ui/toast';
import { EinstellungsKarte } from '../EinstellungsKarte';
import { parseErrorMessage } from '../settingsApi';
import { gleicheAdresse, istNetzwerkAdresse } from './dateien/dateiOrdner';
import { alsMacBefehl, dateinameAusAntwort, speichereDatei, type MacBefehl } from './dateien/launcherApi';
import { MacBefehlInfo, OpenFileLauncherInfo } from './dateien/launcherInfos';
import { MacBefehlAnzeige } from './dateien/MacBefehlAnzeige';

/**
 * Einrichtung des kleinen Hilfsprogramms („OpenFile Launcher“), das
 * `openfile://`-Links annimmt und Excel-, HiCAD- und Tenado-Dateien direkt aus
 * dem gemeinsamen Netzwerk-Ordner öffnet.
 *
 * <p>Windows bekommt eine Einrichtungsdatei zum Herunterladen. Der Mac bekommt
 * stattdessen einen kurzen Befehl fürs Terminal mit Einmal-Link: Eine
 * heruntergeladene Datei ohne Apple-Unterschrift sperrt macOS, was per
 * Terminal geladen wird, nicht.</p>
 *
 * <p>Das Backend baut beides mit der GESPEICHERTEN Netzwerk-Adresse. Deshalb
 * hängt die Karte am gespeicherten Wert, nicht am gerade getippten. Sonst
 * bekäme der PC eine Adresse, die es so gar nicht gibt.</p>
 */

type Betriebssystem = 'windows' | 'mac';

const GESPERRT_GRUND = 'Trag erst unter „Ablageort“ die Netzwerk-Adresse ein und speichere sie.';

interface OpenFileLauncherKarteProps {
    /** Laden und Ladefehler des Ablageorts, an dem die Karte hängt. */
    stand: ComponentProps<typeof EinstellungsKarte>['stand'];
    /** Zuletzt geladene bzw. gespeicherte Netzwerk-Adresse. */
    gespeicherteAdresse: string;
    /** Das Feld „Netzwerk-Adresse“ wurde geändert, aber noch nicht gespeichert. */
    ungespeichert: boolean;
    /**
     * Adresse der Ordner-Freigabe aus dem ERP-Paket, falls eingeschaltet. Ist genau sie gespeichert,
     * bringt die Einrichtung die Zugangsdaten schon mit – das sagt die Karte dazu.
     */
    containerFreigabe?: string | null;
}

export function OpenFileLauncherKarte({ stand, gespeicherteAdresse, ungespeichert, containerFreigabe }: OpenFileLauncherKarteProps) {
    const toast = useToast();
    const [laedt, setLaedt] = useState<Betriebssystem | null>(null);
    const [macBefehl, setMacBefehl] = useState<MacBefehl | null>(null);
    const bereit = istNetzwerkAdresse(gespeicherteAdresse);
    // Über http lädt das Hilfsprogramm später keine neuen Fassungen – es merkt sich die Adresse, über die es geholt wurde.
    const ueberHttp = window.location.protocol !== 'https:';
    const gesperrt = !bereit || laedt !== null;
    const gesperrtGrund = bereit ? undefined : GESPERRT_GRUND;
    // Die Zugangsdaten der Freigabe packt das Backend nur ein, wenn genau ihre Adresse gespeichert ist.
    const freigabeGespeichert = !!containerFreigabe && gleicheAdresse(gespeicherteAdresse, containerFreigabe);

    const hinweis = ungespeichert
        ? 'Die neue Netzwerk-Adresse ist noch nicht gespeichert. Das Hilfsprogramm bekommt die gespeicherte Adresse.'
        : !bereit
            ? 'Trag zuerst unter „Ablageort“ die Netzwerk-Adresse ein (z. B. \\\\server\\zeichnungen) und speichere sie.'
            : null;

    const windowsHerunterladen = async () => {
        setLaedt('windows');
        try {
            const adresse = encodeURIComponent(window.location.origin);
            const res = await fetch(`/api/openfile-launcher/einrichtung/windows?adresse=${adresse}`);
            if (!res.ok) {
                toast.error(await parseErrorMessage(res, 'Das Hilfsprogramm konnte nicht heruntergeladen werden.'));
                return;
            }
            speichereDatei(await res.blob(), dateinameAusAntwort(res));
        } catch {
            toast.error('Das Hilfsprogramm konnte nicht heruntergeladen werden. Der Server ist nicht erreichbar.');
        } finally {
            setLaedt(null);
        }
    };

    const macBefehlErstellen = async () => {
        setLaedt('mac');
        try {
            const adresse = encodeURIComponent(window.location.origin);
            const res = await fetch(`/api/openfile-launcher/einrichtung/mac/befehl?adresse=${adresse}`, { method: 'POST' });
            if (!res.ok) {
                toast.error(await parseErrorMessage(res, 'Der Befehl konnte nicht erstellt werden.'));
                return;
            }
            const neu = alsMacBefehl(await res.json().catch(() => null));
            if (!neu) {
                toast.error('Der Befehl konnte nicht erstellt werden.');
                return;
            }
            setMacBefehl(neu);
        } catch {
            toast.error('Der Befehl konnte nicht erstellt werden. Der Server ist nicht erreichbar.');
        } finally {
            setLaedt(null);
        }
    };

    return (
        <EinstellungsKarte
            icon={<MousePointerClick aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            titel="Dateien direkt am PC öffnen"
            info={<OpenFileLauncherInfo />}
            satz="Excel-, HiCAD- und Tenado-Dateien aus Projekten und Anfragen gehen direkt im passenden Programm auf. Dafür braucht jeder PC einmal ein kleines Hilfsprogramm."
            stand={stand}
        >
            {hinweis && (
                <div
                    role="status"
                    className="flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-800"
                >
                    <AlertTriangle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />
                    <p>{hinweis}</p>
                </div>
            )}

            {containerFreigabe && (
                <p className="max-w-[85ch] text-sm text-slate-700">
                    {freigabeGespeichert
                        ? 'Benutzer und Passwort für den Ordner stecken schon in der Einrichtung. Am PC muss niemand etwas eintippen.'
                        : 'Trag erst unter „Ablageort“ die Adresse der Ordner-Freigabe ein und speichere sie. Dann bringt die Einrichtung Benutzer und Passwort gleich mit.'}
                </p>
            )}

            {ueberHttp && (
                <div className="flex items-start gap-2 rounded-lg border border-slate-200 bg-slate-50 p-3 text-sm text-slate-600">
                    <Info aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
                    <p>
                        Du nutzt das Programm gerade über http. Das Hilfsprogramm für Windows funktioniert, hält sich so
                        aber nicht selbst aktuell; den Befehl für den Mac gibt es nur über https. Richte es über die
                        https-Adresse ein (z. B. die Tailscale-Adresse), dann aktualisiert es sich von selbst.
                    </p>
                </div>
            )}

            <div className="grid gap-4 md:grid-cols-2">
                <SystemSpalte
                    icon={<Monitor aria-hidden="true" className="h-4 w-4 text-slate-500" />}
                    name="Windows"
                    knopf={
                        <AktionsKnopf
                            text="Für Windows herunterladen"
                            icon={<Download aria-hidden="true" className="h-4 w-4" />}
                            laedt={laedt === 'windows'}
                            gesperrt={gesperrt}
                            gesperrtGrund={gesperrtGrund}
                            onKlick={windowsHerunterladen}
                        />
                    }
                >
                    <p className="text-sm text-slate-600">
                        Datei herunterladen und doppelt anklicken. Nur bei dieser Datei aus dem ERP: Warnt Windows mit „Der Computer wurde durch Windows
                        geschützt“, auf „Weitere Informationen“ und dann „Trotzdem ausführen“ klicken.
                        Administrator-Rechte sind nicht nötig. Die Datei löscht sich nach der Einrichtung selbst. Lade sie für
                        jeden PC neu herunter und gib sie nicht weiter.
                    </p>
                </SystemSpalte>
                <SystemSpalte
                    icon={<Laptop aria-hidden="true" className="h-4 w-4 text-slate-500" />}
                    name="Mac"
                    info={<MacBefehlInfo />}
                    knopf={
                        <AktionsKnopf
                            text={macBefehl ? 'Neuen Befehl erstellen' : 'Befehl für Mac erstellen'}
                            icon={<Terminal aria-hidden="true" className="h-4 w-4" />}
                            laedt={laedt === 'mac'}
                            gesperrt={gesperrt}
                            gesperrtGrund={gesperrtGrund}
                            onKlick={macBefehlErstellen}
                        />
                    }
                >
                    {macBefehl
                        // Neuer Befehl = neuer Schlüssel: „Kopiert“ bzw. der Kopier-Hinweis gehören zum alten Befehl.
                        ? <MacBefehlAnzeige key={macBefehl.befehl} {...macBefehl} />
                        : (
                            <p className="text-sm text-slate-600">
                                Ein kurzer Befehl für das Programm „Terminal“ richtet das Hilfsprogramm ein, ohne Download
                                und ohne Warnung von macOS. Administrator-Rechte sind nicht nötig. HiCAD und Tenado gibt es
                                nicht für den Mac. Solche Zeichnungen öffnet der Mac mit dem Programm, das dort dafür
                                eingestellt ist.
                            </p>
                        )}
                </SystemSpalte>
            </div>
        </EinstellungsKarte>
    );
}

interface SystemSpalteProps {
    icon: ReactNode;
    name: string;
    info?: ReactNode;
    knopf: ReactNode;
    children: ReactNode;
}

function SystemSpalte({ icon, name, info, knopf, children }: SystemSpalteProps) {
    return (
        <div className="flex flex-col gap-3 rounded-lg border border-slate-200 p-4">
            {/* Feste Zeilenhöhe = Höhe des (i): Knöpfe und Text beider Spalten stehen auf einer Linie. */}
            <div className="flex min-h-6 items-center gap-1.5">
                <p className="flex items-center gap-2 text-sm font-semibold text-slate-900">
                    {icon}
                    {name}
                </p>
                {info}
            </div>
            {knopf}
            {children}
        </div>
    );
}

interface AktionsKnopfProps {
    text: string;
    icon: ReactNode;
    laedt: boolean;
    gesperrt: boolean;
    gesperrtGrund?: string;
    onKlick: () => void;
}

function AktionsKnopf({ text, icon, laedt, gesperrt, gesperrtGrund, onKlick }: AktionsKnopfProps) {
    return (
        // Der Grund fürs Sperren steht am umgebenden Span: deaktivierte Knöpfe zeigen selbst keinen Tooltip.
        <span title={gesperrtGrund} className="self-start">
            <Button variant="outline" onClick={onKlick} disabled={gesperrt} aria-busy={laedt}>
                {laedt ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" /> : icon}
                {text}
            </Button>
        </span>
    );
}
