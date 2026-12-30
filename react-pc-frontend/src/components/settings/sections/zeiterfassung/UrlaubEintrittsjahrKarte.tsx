import { UserPlus } from 'lucide-react';
import { KartenFuss } from '../../../themen/KartenFuss';
import { AuswahlKarten } from '../../../ui/auswahl-karten';
import { EinstellungsKarte } from '../../EinstellungsKarte';
import type { Einstellung } from '../../useEinstellung';
import { useEntwurf } from '../../useEntwurf';
import { zeiterfassungApi, type UrlaubEintrittsjahrRegel } from './zeiterfassungApi';
import { UrlaubEintrittsjahrInfo } from './ZeiterfassungInfos';

/**
 * Einstellungen → Zeiterfassung: Wie viel Urlaub gibt es im Jahr, in dem jemand
 * anfängt? Voreinstellung ist das Gesetz (voller Urlaub bei Eintritt bis 01.07.).
 * Nur wenn Arbeitsvertrag oder Tarif das Zwölfteln vorsehen, stellt der Betrieb
 * auf „immer anteilig“ um.
 */
export function UrlaubEintrittsjahrKarte({ einstellung, onSaved }: { einstellung: Einstellung<UrlaubEintrittsjahrRegel>; onSaved?: () => void }) {
    const { wert, geaendert, speichert, aendern, speichern } = useEntwurf(einstellung, { onSaved });
    const anteilig = wert?.mehrurlaubAnteilig === true;

    const sichern = () => speichern(zeiterfassungApi.speichereUrlaubEintrittsjahr, {
        erfolg: 'Regel für den Urlaub im Eintrittsjahr gespeichert.',
        fehler: 'Die Regel für den Urlaub im Eintrittsjahr konnte nicht gespeichert werden.',
    });

    return (
        <EinstellungsKarte
            icon={<UserPlus aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            titel="Urlaub im Eintrittsjahr"
            info={<UrlaubEintrittsjahrInfo />}
            satz="Wie viel Urlaub bekommt jemand in dem Jahr, in dem er bei dir anfängt?"
            stand={einstellung}
            speichert={speichert}
            fuss={<KartenFuss geaendert={geaendert} speichert={speichert} onSpeichern={() => void sichern()} was="der Regel für das Eintrittsjahr" />}
        >
            <AuswahlKarten
                beschriftung="Urlaub im Eintrittsjahr"
                wert={anteilig ? 'anteilig' : 'voll'}
                onChange={(neu) => aendern({ mehrurlaubAnteilig: neu === 'anteilig' })}
                optionen={[
                    { wert: 'voll', titel: 'Voller Urlaub bei Eintritt bis 1. Juli', zusatz: 'Gesetzlicher Standard', text: 'Wer bis zum 1. Juli anfängt, bekommt im ersten Jahr den vollen Jahresurlaub. Bei späterem Eintritt ein Zwölftel je vollem Monat.' },
                    { wert: 'anteilig', titel: 'Immer anteilig (laut Vertrag oder Tarif)', text: 'Im ersten Jahr gibt es immer ein Zwölftel je vollem Monat, bei Eintritt bis 1. Juli aber mindestens den gesetzlichen Mindesturlaub.' },
                ]}
            />
            {anteilig && (
                <p className="text-sm text-amber-800">
                    Nur wählen, wenn dein Arbeitsvertrag oder Tarifvertrag das anteilige Rechnen im ersten Jahr vorsieht.
                </p>
            )}
        </EinstellungsKarte>
    );
}
