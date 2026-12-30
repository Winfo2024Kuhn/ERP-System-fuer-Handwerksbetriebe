import { PackageCheck } from 'lucide-react';
import { KartenFuss } from '../../../themen/KartenFuss';
import { AuswahlKarten } from '../../../ui/auswahl-karten';
import { EinstellungsKarte } from '../../EinstellungsKarte';
import type { Einstellung } from '../../useEinstellung';
import { useEntwurf } from '../../useEntwurf';
import { zeiterfassungApi, type WareneingangEinstellung } from './zeiterfassungApi';
import { WareneingangInfo } from './ZeiterfassungInfos';

/**
 * Einstellungen → Zeiterfassung: Was macht die Werkstatt am Handy, wenn Ware kommt?
 * Voreinstellung: nur den Lieferschein scannen.
 */
export function WareneingangKarte({ einstellung, onSaved }: { einstellung: Einstellung<WareneingangEinstellung>; onSaved?: () => void }) {
    const { wert, geaendert, speichert, aendern, speichern } = useEntwurf(einstellung, { onSaved });

    const sichern = () => speichern(zeiterfassungApi.speichereWareneingang, {
        erfolg: 'Einstellung für den Wareneingang gespeichert.',
        fehler: 'Die Einstellung für den Wareneingang konnte nicht gespeichert werden.',
    });

    return (
        <EinstellungsKarte
            icon={<PackageCheck aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            titel="Wareneingang"
            info={<WareneingangInfo />}
            satz="Was machen deine Leute am Handy, wenn Ware in der Werkstatt ankommt?"
            stand={einstellung}
            speichert={speichert}
            fuss={<KartenFuss geaendert={geaendert} speichert={speichert} onSpeichern={() => void sichern()} was="der Einstellung für den Wareneingang" />}
        >
            <AuswahlKarten
                beschriftung="Wareneingang"
                wert={wert?.erweitert ? 'erweitert' : 'scannen'}
                onChange={(neu) => aendern({ erweitert: neu === 'erweitert' })}
                optionen={[
                    { wert: 'scannen', titel: 'Nur Lieferschein scannen', zusatz: 'Voreinstellung', text: 'Der Lieferschein wird fotografiert und abgelegt. Die Ware prüft jeder für sich.' },
                    { wert: 'erweitert', titel: 'Erweiterte Wareneingangskontrolle', text: 'Am Handy steht je Position, was bestellt und was geliefert ist. Mängel mit Foto gehen als Reklamation ans Büro.' },
                ]}
            />
        </EinstellungsKarte>
    );
}
