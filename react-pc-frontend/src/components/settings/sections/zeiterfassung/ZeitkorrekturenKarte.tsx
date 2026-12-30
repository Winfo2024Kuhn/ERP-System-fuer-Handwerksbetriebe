import { CalendarClock } from 'lucide-react';
import { KartenFuss } from '../../../themen/KartenFuss';
import { AuswahlKarten } from '../../../ui/auswahl-karten';
import { EinstellungsKarte } from '../../EinstellungsKarte';
import type { Einstellung } from '../../useEinstellung';
import { useEntwurf } from '../../useEntwurf';
import { zeiterfassungApi, type ZeitkorrekturenRegel } from './zeiterfassungApi';
import { ZeitkorrekturenInfo } from './ZeiterfassungInfos';

/**
 * Einstellungen → Zeiterfassung: Dürfen Mitarbeiter ohne Admin-Recht im Zeitkalender
 * auch andere Tage als heute ändern? Voreinstellung: nur am selben Tag.
 */
export function ZeitkorrekturenKarte({ einstellung, onSaved }: { einstellung: Einstellung<ZeitkorrekturenRegel>; onSaved?: () => void }) {
    const { wert, geaendert, speichert, aendern, speichern } = useEntwurf(einstellung, { onSaved });

    const sichern = () => speichern(zeiterfassungApi.speichereZeitkorrekturen, {
        erfolg: 'Regel für nachträgliche Zeiten gespeichert.',
        fehler: 'Die Regel für nachträgliche Zeiten konnte nicht gespeichert werden.',
    });

    return (
        <EinstellungsKarte
            icon={<CalendarClock aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            titel="Zeiten nachträglich ändern"
            info={<ZeitkorrekturenInfo />}
            satz="Dürfen Mitarbeiter ohne Admin-Recht auch Zeiten ändern, die nicht von heute sind?"
            stand={einstellung}
            speichert={speichert}
            fuss={<KartenFuss geaendert={geaendert} speichert={speichert} onSpeichern={() => void sichern()} was="der Regel für nachträgliche Zeiten" />}
        >
            <AuswahlKarten
                beschriftung="Zeiten nachträglich ändern"
                wert={wert?.nachtraeglichErlaubt ? 'nachtraeglich' : 'heute'}
                onChange={(neu) => aendern({ nachtraeglichErlaubt: neu === 'nachtraeglich' })}
                optionen={[
                    { wert: 'heute', titel: 'Nur am selben Tag', zusatz: 'Voreinstellung', text: 'Mitarbeiter können am PC nur Zeiten von heute eintragen, ändern oder löschen. Alle anderen Tage übernimmt ein Admin.' },
                    { wert: 'nachtraeglich', titel: 'Auch nachträglich', text: 'Mitarbeiter können am PC auch Zeiten von anderen Tagen eintragen, ändern oder löschen, solange der Monat nicht abgeschlossen ist.' },
                ]}
            />
        </EinstellungsKarte>
    );
}
