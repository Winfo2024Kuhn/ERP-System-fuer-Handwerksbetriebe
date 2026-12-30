import { useId, useState } from 'react';
import { FileDiff, RefreshCw } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { NeueVersionInfo } from '../bestellungenInfos';
import type { FassungsVorschlag } from '../ketteTypen';
import type { SpeicherErgebnis } from '../useKartenSperre';
import { VergleichsFenster } from '../vergleich/VergleichsFenster';
import { AbSpalte } from './AbSpalte';
import type { FassungsEntscheidung } from './vorschlaegeApi';
import { belegKurz } from './vorschlagTexte';

interface Props {
    lieferantName: string | null;
    frage: FassungsVorschlag;
    /** Speichert und meldet das Ergebnis. Bei `fehler` bleibt das Fenster offen, sonst ist die Frage erledigt. */
    entscheiden: (entscheidung: FassungsEntscheidung) => Promise<SpeicherErgebnis>;
    onClose: () => void;
}

/** Die Frage „Neue Version?“ mit beiden ABs nebeneinander. Antworten wie an der Bestellung. */
export function FassungsVergleich({ lieferantName, frage: { neu, alt, unterschiede, gruende }, entscheiden, onClose }: Props) {
    const [laeuft, setLaeuft] = useState<FassungsEntscheidung | null>(null);

    const antworte = async (entscheidung: FassungsEntscheidung) => {
        setLaeuft(entscheidung);
        const ergebnis = await entscheiden(entscheidung);
        setLaeuft(null);
        if (ergebnis !== 'fehler') onClose();
    };
    const dreht = (entscheidung: FassungsEntscheidung) => laeuft === entscheidung && <RefreshCw className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />;

    return (
        <VergleichsFenster
            titel="Neue Version?"
            beschreibung={lieferantName || 'Unbekannter Lieferant'}
            symbol={FileDiff}
            info={<NeueVersionInfo />}
            gesperrt={laeuft !== null}
            onClose={onClose}
            schmaleMitte
            links={<AbSpalte titel="Neue AB" ab={neu} />}
            mitte={(
                <div className="min-h-0 min-w-0 space-y-6 overflow-y-auto bg-white p-4">
                    <Punkte titel={`${belegKurz(neu)} gegenüber ${belegKurz(alt)}`} punkte={unterschiede} leer="Dazu hat das Programm keine Angaben. Vergleich die beiden Belege." />
                    {gruende.length > 0 && <Punkte titel="Darum fragt das Programm" punkte={gruende} />}
                </div>
            )}
            rechts={<AbSpalte titel="Alte AB" ab={alt} />}
            fussText={(
                <p className="min-w-0 flex-1 break-words text-sm text-slate-700">{belegKurz(neu)} ist vermutlich die neue Version von {belegKurz(alt)}.</p>
            )}
            fussKnoepfe={(
                <>
                    <Button size="sm" variant="outline" disabled={laeuft !== null} onClick={onClose}>Schließen</Button>
                    <Button size="sm" variant="outline" disabled={laeuft !== null} onClick={() => void antworte('BEIDE_GELTEN')}>{dreht('BEIDE_GELTEN')}Nein, beide gelten</Button>
                    <Button size="sm" disabled={laeuft !== null} onClick={() => void antworte('NEUE_VERSION')}>{dreht('NEUE_VERSION')}Ja, neue Version</Button>
                </>
            )}
        />
    );
}

function Punkte({ titel, punkte, leer }: { titel: string; punkte: readonly string[]; leer?: string }) {
    const id = useId();
    return (
        <div className="text-sm leading-6">
            <p id={id} className="break-words font-semibold text-slate-900">{titel}</p>
            {punkte.length === 0 ? <p className="text-slate-600">{leer}</p> : (
                <ul aria-labelledby={id} className="mt-1 list-disc space-y-1 pl-5 text-slate-700 marker:text-slate-400">
                    {punkte.map(punkt => <li key={punkt} className="break-words">{punkt}</li>)}
                </ul>
            )}
        </div>
    );
}
