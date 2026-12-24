import { useUngespeichert } from '../../themen/useUngespeichert';
import { BereichThemen, type BereichProps } from '../BereichThemen';
import { useEinstellung } from '../useEinstellung';
import { useEntwurf } from '../useEntwurf';
import { AblageortKarte } from './dateien/AblageortKarte';
import { dateiThemen, ladeDateiOrdner } from './dateien/dateiOrdner';
import { OpenFileLauncherKarte } from './OpenFileLauncherKarte';

/**
 * Reiter „Dateien“: Ablageort und Hilfsprogramm zum direkten Öffnen.
 *
 * <p>Der Entwurf des Ablageorts liegt hier und nicht in der Karte: Das
 * Hilfsprogramm sagt, dass eine getippte Adresse noch nicht gespeichert ist,
 * und der Wechsel zwischen beiden Themen verwirft sie nicht.</p>
 */
export function DateiOrdnerSection({ thema, onThema, onSaved }: BereichProps) {
    const einstellung = useEinstellung('datei-ordner', ladeDateiOrdner, 'Datei-Ordner konnte nicht geladen werden.');
    const formular = useEntwurf(einstellung, { onSaved });
    useUngespeichert(formular.geaendert, { was: 'dem Ablageort', verwerfen: formular.verwerfen, speichert: formular.speichert, bleibtBeiThemenwechsel: true });

    const gespeichert = einstellung.wert;
    const gespeicherteAdresse = gespeichert?.networkUrl ?? '';
    return (
        <BereichThemen reiter="dateien" ariaLabel="Themen der Dateien" gruppen={dateiThemen(gespeichert, formular.geaendert)} thema={thema} onThema={onThema}>
            {(offen) => offen === 'oeffnen' ? (
                <OpenFileLauncherKarte
                    stand={einstellung}
                    gespeicherteAdresse={gespeicherteAdresse}
                    ungespeichert={(formular.wert?.networkUrl ?? '').trim() !== gespeicherteAdresse.trim()}
                    containerFreigabe={gespeichert?.containerFreigabe}
                />
            ) : (
                <AblageortKarte einstellung={einstellung} formular={formular} />
            )}
        </BereichThemen>
    );
}
