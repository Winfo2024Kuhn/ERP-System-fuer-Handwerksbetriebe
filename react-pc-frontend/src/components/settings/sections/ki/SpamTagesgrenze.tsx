import { useId, useState, type FormEvent } from 'react';
import { Loader2, Save } from 'lucide-react';
import { Button } from '../../../ui/button';
import { HintergrundInfo } from '../../../ui/info-button';
import { Input } from '../../../ui/input';
import { useToast } from '../../../ui/toast';
import { useUngespeichert } from '../../../themen/useUngespeichert';
import { cn } from '../../../../lib/utils';
import { pruefeTageslimit, speichereKiTageslimit } from '../../../../features/ki/kiEinstellungenApi';
import type { KiEinstellungen, KiFunktion } from '../../../../features/ki/kiEinstellungenApi';

interface Props {
    funktion: Pick<KiFunktion, 'funktion' | 'tageslimit' | 'heuteVerbraucht'>;
    onAenderung: (stand: KiEinstellungen) => void;
}

const zahl = (wert: number) => wert.toLocaleString('de-DE');

/**
 * „Höchstens … Prüfungen pro Tag“ für die Spam-Prüfung per KI, darunter der Verbrauch von heute. Prüft vor dem
 * Senden (0–5000), speichert über `PUT …/tageslimit` und zeigt die Meldung des Servers am Feld.
 * Der Aufrufer setzt `key` auf die gespeicherte Grenze, damit das Feld einem neuen Stand folgt.
 */
export function SpamTagesgrenze({ funktion, onAenderung }: Props) {
    const toast = useToast();
    const feldId = useId();
    const fehlerId = useId();
    const gespeichert = funktion.tageslimit == null ? '' : String(funktion.tageslimit);
    const [entwurf, setEntwurf] = useState(gespeichert);
    const [fehler, setFehler] = useState<string | null>(null);
    const [speichert, setSpeichert] = useState(false);
    const geaendert = entwurf.trim() !== gespeichert;
    useUngespeichert(geaendert, { was: 'der Tagesgrenze', speichert });

    const speichern = (ereignis?: FormEvent) => {
        ereignis?.preventDefault();
        if (speichert || !geaendert) return;
        const geprueft = pruefeTageslimit(entwurf);
        if ('fehler' in geprueft) {
            setFehler(geprueft.fehler);
            toast.error(geprueft.fehler);
            return;
        }
        setSpeichert(true);
        setFehler(null);
        speichereKiTageslimit(funktion.funktion, geprueft.wert)
            .then((stand) => {
                toast.success(`Höchstens ${zahl(geprueft.wert)} Prüfungen pro Tag gespeichert.`);
                onAenderung(stand);
            })
            .catch((e: unknown) => {
                const meldung = e instanceof Error ? e.message : 'Die Tagesgrenze konnte nicht gespeichert werden.';
                setFehler(meldung);
                toast.error(meldung);
            })
            .finally(() => setSpeichert(false));
    };

    const { tageslimit, heuteVerbraucht } = funktion;
    const erreicht = tageslimit != null && heuteVerbraucht != null && heuteVerbraucht >= tageslimit;

    return (
        <form onSubmit={speichern} className="sm:col-span-2" noValidate>
            <div className="flex flex-wrap items-center gap-2 text-sm text-slate-700">
                <label htmlFor={feldId}>Höchstens</label>
                <Input id={feldId} inputMode="numeric" autoComplete="off" value={entwurf} disabled={speichert}
                    aria-label="Höchstens so viele Prüfungen pro Tag" aria-invalid={fehler ? true : undefined}
                    aria-describedby={fehler ? fehlerId : undefined}
                    onChange={(e) => { setEntwurf(e.target.value); setFehler(null); }}
                    className={cn('w-24 tabular-nums text-right', fehler && 'border-red-600 focus:ring-red-600')} />
                <span>Prüfungen pro Tag</span>
                <HintergrundInfo titel="Tagesgrenze"
                    hintergrund="Jede Prüfung kostet beim KI-Anbieter einen sehr kleinen Betrag, deutlich unter einem Cent. Die Grenze deckelt die Kosten pro Tag."
                    wirkung="Ist die Grenze erreicht, wird bis zum nächsten Tag keine E-Mail mehr an die KI geschickt. Unklare E-Mails bleiben dann mit dem Hinweis „Vielleicht Spam“ im Posteingang. Mit 0 wird die KI nie gefragt." />
                <Button type="submit" variant="outline" size="sm" disabled={!geaendert || speichert}
                    title={geaendert ? undefined : 'Erst eine andere Zahl eintragen.'}>
                    {speichert ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" /> : <Save aria-hidden="true" className="h-4 w-4" />}
                    Grenze speichern
                </Button>
            </div>
            {fehler && <p id={fehlerId} className="mt-1 text-sm text-red-700">{fehler}</p>}
            {tageslimit != null && heuteVerbraucht != null && (
                <p className="mt-1 text-sm text-slate-600 tabular-nums">Heute geprüft: {zahl(heuteVerbraucht)} von {zahl(tageslimit)}</p>
            )}
            {erreicht && (
                <p className="mt-1 text-sm text-amber-800">Grenze für heute erreicht. Unklare E-Mails bleiben bis morgen mit Hinweis im Posteingang.</p>
            )}
        </form>
    );
}
