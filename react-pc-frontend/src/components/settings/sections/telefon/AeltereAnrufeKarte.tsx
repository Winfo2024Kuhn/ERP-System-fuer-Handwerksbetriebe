import { useState } from 'react';
import { History, Loader2 } from 'lucide-react';
import { holeAeltereNach } from '../../../../features/telefon/api';
import type { AbholErgebnis } from '../../../../features/telefon/types';
import { fehlerText } from '../../../../lib/apiFehler';
import { Button } from '../../../ui/button';
import { Input } from '../../../ui/input';
import { Label } from '../../../ui/label';
import { useToast } from '../../../ui/toast';
import { ThemenKarte } from '../../../themen/ThemenKarte';
import { TestResultBanner } from '../../settingsUi';
import { ganzeZahl } from './fritzboxEntwurf';

const FEHLER = 'Ältere Anrufe konnten nicht abgerufen werden.';

function ergebnisText(ergebnis: AbholErgebnis): string {
    if (!ergebnis.erfolgreich) return ergebnis.meldung;
    return `${ergebnis.neueAnrufe} Anrufe und ${ergebnis.neueSprachnachrichten} Nachrichten abgerufen`
        + (ergebnis.nachtraeglichZugeordnet > 0 ? `, ${ergebnis.nachtraeglichZugeordnet} nachträglich zugeordnet.` : '.');
}

/** Einmaliger Abruf der letzten Tage. `anbindungAktiv` ist der gespeicherte Stand der Telefon-Anbindung. */
export function AeltereAnrufeKarte({ anbindungAktiv }: { anbindungAktiv: boolean }) {
    const toast = useToast();
    const [tage, setTage] = useState('365');
    const [laeuft, setLaeuft] = useState(false);
    const [ergebnis, setErgebnis] = useState<AbholErgebnis | null>(null);

    const abrufen = async () => {
        const anzahlTage = ganzeZahl(tage, 1, 999);
        if (anzahlTage === null) {
            toast.error('Bitte eine ganze Zahl zwischen 1 und 999 Tagen angeben.');
            return;
        }
        setLaeuft(true);
        setErgebnis(null);
        try {
            const neu = await holeAeltereNach(anzahlTage);
            setErgebnis(neu);
            if (!neu.erfolgreich) toast.error(neu.meldung || FEHLER);
            window.dispatchEvent(new Event('notifications:refresh'));
        } catch (e) {
            toast.error(fehlerText(e, FEHLER));
        } finally {
            setLaeuft(false);
        }
    };

    return (
        <ThemenKarte
            icon={<History aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            titel="Ältere Anrufe abrufen"
            satz="Ruft einmalig Anrufe der letzten Tage und alle Nachrichten vom Anrufbeantworter ab, die noch nicht im Programm sind."
        >
            <div className="flex flex-wrap items-end gap-3">
                <div className="w-40">
                    <Label htmlFor="telefon-tage">Zeitraum (Tage)</Label>
                    <Input id="telefon-tage" inputMode="numeric" value={tage} onChange={(e) => setTage(e.target.value.replace(/\D/g, ''))} placeholder="365" />
                </div>
                <Button variant="outline" onClick={() => void abrufen()} disabled={laeuft || !anbindungAktiv}>
                    {laeuft ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" /> : <History aria-hidden="true" className="h-4 w-4" />}
                    {laeuft ? 'Wird abgerufen …' : 'Ältere Anrufe abrufen'}
                </Button>
            </div>
            {!anbindungAktiv && <p className="mt-2 text-sm text-slate-600">Geht erst, wenn die Telefon-Anbindung unter „FRITZ!Box“ aktiviert und gespeichert ist.</p>}
            {ergebnis && <TestResultBanner className="mt-3" result={{ success: ergebnis.erfolgreich, message: ergebnisText(ergebnis) }} />}
        </ThemenKarte>
    );
}
