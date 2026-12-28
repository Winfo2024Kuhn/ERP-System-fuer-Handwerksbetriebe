import { useRef, useState } from 'react';
import { FolderCheck, FolderOpen, Loader2 } from 'lucide-react';
import { KartenFuss } from '../../../themen/KartenFuss';
import { Button } from '../../../ui/button';
import { InfoAbschnitt, InfoButton } from '../../../ui/info-button';
import { Input } from '../../../ui/input';
import { Label } from '../../../ui/label';
import { EinstellungsKarte } from '../../EinstellungsKarte';
import type { TestResult } from '../../settingsApi';
import { TestResultBanner } from '../../settingsUi';
import type { Einstellung } from '../../useEinstellung';
import type { useEntwurf } from '../../useEntwurf';
import { ContainerFreigabeHinweis } from './ContainerFreigabeHinweis';
import { abweichenderOrdner, gleicheAdresse, speichereDateiOrdner, type DateiOrdner } from './dateiOrdner';
import { FreigabeDienstHinweis } from './FreigabeDienstHinweis';
import { WindowsFreigabeAnleitung } from './WindowsFreigabeAnleitung';

/** Was in die beiden Felder passt, hängt davon ab, ob der Server unter Windows läuft. */
const ORDNER_TEXTE = {
    windows: {
        label: 'Ordner auf diesem Rechner',
        platzhalter: 'C:\\Zeichnungen',
        hilfe: 'Ein Ordner, ein Netzlaufwerk (Z:\\Zeichnungen) oder eine Netzwerk-Adresse.',
        eintragen: 'Einen lokalen Ordner (C:\\Zeichnungen), ein Netzlaufwerk (Z:\\Zeichnungen) oder eine Netzwerk-Adresse (\\\\server\\zeichnungen).',
        adresseHilfe: 'So erreichen andere Rechner den Ordner. Leer lassen, wenn nur dieser Rechner ihn nutzt.',
    },
    server: {
        label: 'Ordner auf dem Server',
        platzhalter: '/app/uploads/CADdrawings',
        hilfe: 'Ein Ordner auf dem Server, auf dem das Programm läuft. Meist passt der eingetragene schon.',
        eintragen: 'Einen Ordner auf dem Server, z. B. /app/uploads/CADdrawings. In Docker muss er unter /app/uploads liegen. Laufwerke wie Z: und Netzwerk-Adressen gehen hier nicht.',
        adresseHilfe: 'So erreichen andere Rechner den Ordner. Leer lassen, wenn ihr Dateien nur hoch- und herunterladet.',
    },
};

interface AblageortKarteProps {
    einstellung: Einstellung<DateiOrdner>;
    /** Liegt im Reiter, damit die getippte Adresse den Themenwechsel überlebt. */
    formular: ReturnType<typeof useEntwurf<DateiOrdner>>;
}

/**
 * Gemeinsamer Ablageort für Zeichnungen und Dateien (HiCAD, Tenado, Excel).
 *
 * <p>Der Ordner liegt auf dem Server-Rechner. Damit Kollegen ihn erreichen,
 * braucht es zusätzlich eine Netzwerk-Adresse. Läuft die Ordner-Freigabe aus dem
 * ERP-Paket, bietet die Karte deren Adresse zum Eintragen an. Sonst zeigt sie auf
 * einem Windows-Server die Anleitung zum Freigeben, auf jedem anderen nur den
 * Hinweis auf diesen Dienst: Windows-Schritte und -Pfade helfen dort nicht.</p>
 */
export function AblageortKarte({ einstellung, formular }: AblageortKarteProps) {
    const [laeuft, setLaeuft] = useState<'test' | 'freigabe' | null>(null);
    const [ergebnis, setErgebnis] = useState<TestResult | null>(null);
    const adresseRef = useRef<HTMLInputElement>(null);
    const { wert: ordner, geaendert, speichert } = formular;
    const texte = ordner?.windowsServer === false ? ORDNER_TEXTE.server : ORDNER_TEXTE.windows;

    const rufe = async (art: 'test' | 'freigabe', url: string, init: RequestInit, fehler: string) => {
        setLaeuft(art);
        setErgebnis(null);
        try {
            const res = await fetch(url, init);
            setErgebnis(await res.json());
        } catch {
            setErgebnis({ success: false, message: fehler });
        } finally {
            setLaeuft(null);
        }
    };
    const pruefen = () => rufe('test', '/api/settings/datei-ordner/test', {
        method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ pfad: ordner?.pfad }),
    }, 'Prüfung fehlgeschlagen. Der Server ist nicht erreichbar.');
    const freigeben = () => rufe('freigabe', '/api/settings/datei-ordner/freigeben', { method: 'POST' }, 'Freigabe fehlgeschlagen. Der Server ist nicht erreichbar.');

    const pfadFehlt = !ordner?.pfad.trim();
    return (
        <EinstellungsKarte
            icon={<FolderOpen aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            titel="Wo sollen Zeichnungen und Dateien liegen?"
            info={<AblageortInfo eintragen={texte.eintragen} />}
            satz="In diesen Ordner legt das Programm Zeichnungen (HiCAD, Tenado) und Tabellen, die du an Projekten hochlädst."
            stand={einstellung}
            speichert={speichert}
            fuss={(
                <KartenFuss geaendert={geaendert} speichert={speichert} gesperrt={pfadFehlt ? 'Trag einen Ordner ein.' : null} melden={false}
                    onSpeichern={() => void formular.speichern(speichereDateiOrdner, {
                        erfolg: 'Datei-Ordner gespeichert.', fehler: 'Datei-Ordner konnte nicht gespeichert werden.',
                    })} />
            )}
        >
            {ordner && (
                <>
                    <div className="grid gap-5 xl:grid-cols-2">
                        <div>
                            <Label htmlFor="dateiOrdnerPfad">{texte.label}</Label>
                            <div className="flex flex-col gap-2 sm:flex-row">
                                <Input id="dateiOrdnerPfad" className="min-w-0 flex-1" value={ordner.pfad} placeholder={texte.platzhalter}
                                    onChange={(e) => formular.aendern({ ...ordner, pfad: e.target.value })} />
                                <Button variant="outline" onClick={() => void pruefen()} disabled={laeuft === 'test' || pfadFehlt}>
                                    {laeuft === 'test'
                                        ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" />
                                        : <FolderCheck aria-hidden="true" className="h-4 w-4" />}
                                    {laeuft === 'test' ? 'Prüfe …' : 'Ordner prüfen'}
                                </Button>
                            </div>
                            <p className="mt-1 text-xs text-slate-500">{texte.hilfe}</p>
                        </div>
                        <div>
                            <Label htmlFor="dateiOrdnerNetworkUrl">Netzwerk-Adresse für Kollegen (optional)</Label>
                            <Input ref={adresseRef} id="dateiOrdnerNetworkUrl" value={ordner.networkUrl} placeholder="\\server\zeichnungen"
                                onChange={(e) => formular.aendern({ ...ordner, networkUrl: e.target.value })} />
                            <p className="mt-1 text-xs text-slate-500">{texte.adresseHilfe}</p>
                        </div>
                    </div>
                    <TestResultBanner result={ergebnis} />
                    {ordner.containerFreigabe ? (
                        <ContainerFreigabeHinweis
                            adresse={ordner.containerFreigabe}
                            eingetragen={gleicheAdresse(ordner.networkUrl, ordner.containerFreigabe)}
                            abweichenderOrdner={abweichenderOrdner(ordner)}
                            onEintragen={() => {
                                formular.aendern({ ...ordner, networkUrl: ordner.containerFreigabe! });
                                // Der Knopf verschwindet: Der Fokus geht dorthin, wo die Adresse jetzt steht.
                                adresseRef.current?.focus();
                            }}
                        />
                    ) : ordner.windowsServer ? (
                        <WindowsFreigabeAnleitung freigebend={laeuft === 'freigabe'} pfadFehlt={pfadFehlt} onFreigeben={() => void freigeben()} />
                    ) : (
                        <FreigabeDienstHinweis adresseEingetragen={!!ordner.networkUrl.trim()} />
                    )}
                </>
            )}
        </EinstellungsKarte>
    );
}

function AblageortInfo({ eintragen }: { eintragen: string }) {
    return (
        <InfoButton titel="Ablageort für Zeichnungen und Dateien">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>
                    In diesen Ordner legt das Programm Zeichnungen aus HiCAD (.sza) und Tenado (.tcd) sowie Tabellen
                    (Excel, CSV, OpenOffice), die du an Projekten hochlädst. Andere Dateien wie PDFs und Fotos speichert
                    das Programm an seinem eigenen Ablageort.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was kannst du eintragen?">
                <p>{eintragen}</p>
            </InfoAbschnitt>
        </InfoButton>
    );
}
