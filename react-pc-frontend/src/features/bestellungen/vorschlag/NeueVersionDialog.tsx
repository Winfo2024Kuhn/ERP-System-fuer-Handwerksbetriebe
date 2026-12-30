import { useState } from 'react';
import { FileDiff, RefreshCw } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { NeueVersionInfo } from '../bestellungenInfos';
import { geltendeBelege } from '../geltendeBelege';
import type { DokumentenKette, KetteDokument } from '../ketteTypen';
import type { SpeicherErgebnis } from '../useKartenSperre';
import { VergleichsFenster } from '../vergleich/VergleichsFenster';
import { AbSpalte } from './AbSpalte';
import { AlteAbWaehlen } from './AlteAbWaehlen';
import { belegKurz } from './vorschlagTexte';

interface Props {
    kette: DokumentenKette;
    /** Speichert und meldet das Ergebnis. Nur bei `ok` geht der Dialog zu. */
    speichern: (neu: KetteDokument, alt: KetteDokument) => Promise<SpeicherErgebnis>;
    onClose: () => void;
}

/** Von Hand sagen, welche AB durch die dieser Bestellung überholt ist: links die neue, rechts die gewählte alte. */
export function NeueVersionDialog({ kette, speichern, onClose }: Props) {
    const abs = geltendeBelege(kette.dokumente, 'AUFTRAGSBESTAETIGUNG');
    const [neu, setNeu] = useState<KetteDokument | null>(abs[0] ?? null);
    const [alt, setAlt] = useState<KetteDokument | null>(null);
    const [laeuft, setLaeuft] = useState(false);
    /** Zählt hoch, wenn die Liste der alten ABs überholt ist. */
    const [listenStand, setListenStand] = useState(0);

    const sichern = async () => {
        if (!neu || !alt) return;
        setLaeuft(true);
        const ergebnis = await speichern(neu, alt);
        setLaeuft(false);
        if (ergebnis === 'ok') onClose();
        if (ergebnis === 'ueberholt') {
            // Die gewählte AB ist vielleicht schon ersetzt: nicht noch einmal anbieten
            setAlt(null);
            setListenStand(stand => stand + 1);
        }
    };

    return (
        <VergleichsFenster
            titel="Neue Version festlegen"
            beschreibung={kette.lieferantName || 'Unbekannter Lieferant'}
            symbol={FileDiff}
            info={<NeueVersionInfo />}
            gesperrt={laeuft}
            onClose={onClose}
            schmaleMitte
            links={(
                <AbSpalte titel="Neue AB" ab={neu} reiter={neu && abs.length > 1 ? {
                    name: 'Welche AB ist die neue?', belege: abs, aktivId: neu.id, beschriftung: belegKurz, gesperrt: laeuft,
                    onWechsel: ab => { setNeu(ab); setAlt(null); },
                } : undefined} />
            )}
            mitte={(
                <fieldset disabled={laeuft} className="flex min-h-0 min-w-0 flex-col bg-white">
                    {neu && <AlteAbWaehlen key={neu.id} neu={neu} gewaehlt={alt} stand={listenStand} gesperrt={laeuft} onWaehlen={setAlt} />}
                </fieldset>
            )}
            rechts={<AbSpalte titel="Alte AB" ab={alt} hinweis="Klick in der Mitte eine AB an, dann steht sie hier." />}
            fussText={(
                <p className="min-w-0 flex-1 break-words text-sm text-slate-700" aria-live="polite">
                    {neu && alt ? `${belegKurz(neu)} ersetzt ${belegKurz(alt)}` : 'Noch keine alte AB gewählt.'}
                </p>
            )}
            fussKnoepfe={(
                <>
                    <Button size="sm" variant="outline" onClick={onClose} disabled={laeuft}>Abbrechen</Button>
                    <span title={alt ? undefined : 'Wähl zuerst die alte AB.'}>
                        <Button size="sm" onClick={() => void sichern()} disabled={!neu || !alt || laeuft} aria-busy={laeuft}>
                            {laeuft && <RefreshCw className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />}
                            Speichern
                        </Button>
                    </span>
                </>
            )}
        />
    );
}
