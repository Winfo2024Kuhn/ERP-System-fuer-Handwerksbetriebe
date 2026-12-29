import type { ReactNode } from 'react';
import { History, Loader2 } from 'lucide-react';
import { WarnHinweis } from '../../pdfDialog/WarnHinweis';
import { Button } from '../../ui/button';
import { LadeAnzeige, VerbindungsHinweis } from '../../ui/lade-anzeige';
import { SeitenPanel } from '../../ui/seiten-panel';
import { formatBytes } from '../../../lib/dateiGroesse';
import type { ProjektDokument } from '../../../types';
import { letzterFehlerText, speicherHinweis } from './dateiStaende';
import { StaendeInfo } from './StaendeInfo';
import { StandZeile } from './StandZeile';
import { useDateiStaende } from './useDateiStaende';

const FEHLT_AUS = 'Die Datei liegt nicht mehr im Ordner. Deshalb lassen sich keine Stände aufheben.';
const FEHLT_AN = 'Die Datei liegt nicht mehr im Ordner. Du kannst die Stände nur noch herunterladen.';

interface Props {
    doc: ProjektDokument;
    /** Gespeicherter Name der Datei im Ordner. */
    dateiname: string;
    onAktiv: (dokumentId: number, aktiv: boolean) => void;
    onSchliessen: () => void;
}

/** Ansicht „Frühere Stände“ einer Planungsdatei am rechten Rand: einschalten, ansehen, zurückholen, ausschalten. */
export function DateiStaendePanel({ doc, dateiname, onAktiv, onSchliessen }: Props) {
    const { daten, fehler, vorgang, neuLaden, einschalten, ausschalten, wiederherstellen, herunterladen } =
        useDateiStaende({ dokumentId: doc.id, dateiname, anzeigeName: doc.originalDateiname, onAktiv });
    const dateiFehlt = daten !== null && daten.dateigroesse === null;
    const wirdGespeichert = vorgang !== null && vorgang.art !== 'herunterladen';

    let inhalt: ReactNode;
    if (fehler) {
        inhalt = <div className="flex justify-center py-16"><VerbindungsHinweis text={fehler} onErneut={() => void neuLaden()} /></div>;
    } else if (!daten) {
        inhalt = <LadeAnzeige text="Stände werden geladen …" onErneut={() => void neuLaden()} />;
    } else if (!daten.aktiv) {
        const laeuft = vorgang?.art === 'einschalten';
        inhalt = (
            <div className="space-y-4 text-sm text-slate-700">
                <p>Das Programm hebt die fünf letzten Stände dieser Datei auf. Geht beim Bearbeiten etwas schief, holst du einen früheren Stand zurück.</p>
                <WarnHinweis text={daten.dateigroesse === null ? FEHLT_AUS : speicherHinweis(daten.dateigroesse, daten.zusatzSpeicherMax ?? undefined)} />
                <Button disabled={vorgang !== null || dateiFehlt} title={dateiFehlt ? FEHLT_AUS : undefined} onClick={() => void einschalten()}>
                    {laeuft ? <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" /> : <History className="h-4 w-4" aria-hidden="true" />}
                    {laeuft ? 'Wird eingeschaltet …' : 'Stände aufheben'}
                </Button>
            </div>
        );
    } else {
        const letzterFehler = letzterFehlerText(daten.letzterFehler);
        const neuGespeichert = !letzterFehler && !dateiFehlt && daten.staende.length > 0 && !daten.staende.some(s => s.aktuell);
        inhalt = (
            <div className="space-y-4">
                {letzterFehler && <WarnHinweis text={letzterFehler} />}
                <p className="text-sm text-slate-600">
                    Belegter Speicher: <span className="font-medium tabular-nums text-slate-900">{formatBytes(daten.belegterSpeicher)}</span>
                </p>
                {dateiFehlt && <WarnHinweis text={FEHLT_AN} />}
                {neuGespeichert && (
                    <p className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-sm text-slate-700">
                        Die Datei wurde seit dem letzten Stand neu gespeichert. Hat sich der Inhalt geändert, kommt ein neuer Stand dazu, sobald sie rund 10 Minuten nicht mehr neu gespeichert wurde.
                    </p>
                )}
                {daten.staende.length === 0
                    ? <p className="text-sm text-slate-600">Noch kein Stand aufgehoben.</p>
                    : (
                        <ul className="space-y-3">
                            {daten.staende.map(stand => (
                                <StandZeile
                                    key={stand.id}
                                    stand={stand}
                                    vorgang={vorgang}
                                    sperrgrund={dateiFehlt ? FEHLT_AN : null}
                                    onHerunterladen={() => void herunterladen(stand)}
                                    onWiederherstellen={() => void wiederherstellen(stand)}
                                />
                            ))}
                        </ul>
                    )}
            </div>
        );
    }

    return (
        <SeitenPanel
            offen
            onOffenChange={offen => { if (!offen && !wirdGespeichert) onSchliessen(); }}
            titel="Frühere Stände"
            titelZusatz={<StaendeInfo />}
            untertitel={<span className="[overflow-wrap:anywhere]">{doc.originalDateiname}</span>}
            fuss={daten?.aktiv && !fehler && (
                <Button size="sm" variant="ghost" className="text-slate-600 hover:bg-slate-200" disabled={vorgang !== null} onClick={() => void ausschalten()}>
                    {vorgang?.art === 'ausschalten' && <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />}
                    Keine Stände mehr aufheben
                </Button>
            )}
        >
            {inhalt}
        </SeitenPanel>
    );
}
