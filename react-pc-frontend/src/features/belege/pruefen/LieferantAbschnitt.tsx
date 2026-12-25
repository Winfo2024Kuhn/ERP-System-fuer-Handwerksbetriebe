import { useId, useState, type Ref } from 'react';
import { Truck, X } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { inputCls } from '../../../components/kasse/belegFormat';
import type { LieferantSuchErgebnis } from '../../../components/LieferantSearchModal';
import { PruefAbschnitt } from './PruefAbschnitt';

export interface GewaehlterLieferant {
    /** `0` = ausdrücklich entfernt, `null` = nie einer gewählt. */
    id: number | null;
    name: string;
}

interface Props {
    lieferant: GewaehlterLieferant;
    onChange: (lieferant: GewaehlterLieferant) => void;
    /** Öffnet die Lieferantensuche, bei Bedarf mit einem Startbegriff. */
    onSuchen: (startsuche: string) => void;
    /** Von der KI gelesener Name, falls er vom gewählten abweicht. */
    kiName?: string | null;
    /** Offene Rechnung: Ohne Lieferanten lässt sich nicht speichern. */
    pflicht: boolean;
    fehler: string | null;
    /** Knopf „Wählen“/„Wechseln“, um bei einem Fehler den Fokus dorthin zu setzen. */
    knopfRef: Ref<HTMLButtonElement>;
}

/** Lieferant mit genau diesem Namen, sonst `null` (auch wenn die Suche scheitert, dann öffnet sich die Auswahl). */
async function sucheGenau(name: string): Promise<LieferantSuchErgebnis | null> {
    try {
        const res = await fetch(`/api/lieferanten?size=100&q=${encodeURIComponent(name)}`);
        const daten = res.ok ? await res.json() as { lieferanten?: LieferantSuchErgebnis[] } : null;
        return daten?.lieferanten?.find(l => l.lieferantenname === name) ?? null;
    } catch {
        return null;
    }
}

/** „Von wem war der Beleg?“ mit Wählen, Wechseln, Entfernen und dem von der KI gelesenen Namen. */
export function LieferantAbschnitt({ lieferant, onChange, onSuchen, kiName, pflicht, fehler, knopfRef }: Props) {
    const fehlerId = useId();
    const [sucht, setSucht] = useState(false);
    const gewaehlt = Boolean(lieferant.id);

    const kiUebernehmen = async (name: string) => {
        setSucht(true);
        const treffer = await sucheGenau(name);
        setSucht(false);
        if (treffer) onChange({ id: treffer.id, name: treffer.lieferantenname });
        else onSuchen(name);
    };

    return (
        <PruefAbschnitt
            titel="Von wem war der Beleg?"
            text={pflicht ? 'Pflicht, solange die Rechnung noch nicht bezahlt ist.' : 'Wähl den passenden Lieferanten.'}
            info={{
                hintergrund: 'Mit Lieferant läuft der Beleg wie eine Rechnung aus einer E-Mail. Er steht dann unter Bestellungen in der Kette. Ohne Lieferant findest du ihn dort oben rechts unter Belegkosten zuordnen.',
                wirkung: 'Beispiel: Du trägst bei einer Tankquittung die Tankstelle ein. Dann ordnest du sie unter Bestellungen einer Baustelle oder Kostenstelle zu.',
            }}
        >
            <div className="flex items-center gap-2">
                <input type="text" readOnly aria-label="Lieferant" value={lieferant.name} placeholder="Kein Lieferant"
                    className={`${inputCls} bg-slate-50 ${fehler ? 'border-red-500' : ''}`} />
                <Button ref={knopfRef} variant="outline" type="button" onClick={() => onSuchen('')} aria-describedby={fehler ? fehlerId : undefined}>
                    <Truck className="h-4 w-4" aria-hidden="true" />{gewaehlt ? 'Wechseln' : 'Wählen'}
                </Button>
                {gewaehlt && (
                    <Button variant="ghost" type="button" className="text-slate-600" onClick={() => onChange({ id: 0, name: '' })}>
                        <X className="h-4 w-4" aria-hidden="true" />Entfernen
                    </Button>
                )}
            </div>
            {fehler && <p id={fehlerId} role="alert" className="mt-2 text-sm font-medium text-red-700">{fehler}</p>}
            {kiName && kiName !== lieferant.name && (
                <div className="mt-3 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">
                    {gewaehlt ? `Eingetragen: ${lieferant.name}. ` : ''}Die KI hat gelesen: {kiName}.{' '}
                    <Button type="button" size="sm" variant="outline" disabled={sucht} className="ml-2 border-amber-300 text-amber-900" onClick={() => void kiUebernehmen(kiName)}>
                        Übernehmen
                    </Button>
                </div>
            )}
        </PruefAbschnitt>
    );
}
