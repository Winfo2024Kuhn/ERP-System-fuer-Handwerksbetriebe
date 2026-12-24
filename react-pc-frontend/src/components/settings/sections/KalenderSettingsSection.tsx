import { BereichThemen, type BereichProps } from '../BereichThemen';
import { EinstellungsKarte } from '../EinstellungsKarte';
import { AnfrageFristKarte } from './kalender/AnfrageFristKarte';
import { SichtregelnKarte } from './kalender/SichtregelnKarte';
import { kalenderThemen } from './kalender/kalenderEinstellungen';
import { useKalenderEinstellungen } from './kalender/useKalenderEinstellungen';

/**
 * Reiter „Kalender“ (nur Admin): Rückmelde-Termine für Website-Anfragen und
 * wer welche Arten von Einträgen sieht. Beide Karten speichern über
 * `PUT /api/kalender/einstellungen` und lassen den Teil der anderen unverändert.
 */
export function KalenderSettingsSection({ thema, onThema, onSaved }: BereichProps) {
    const { gespeichert, abteilungen, laedt, ladeFehler, erneutLaden, speichern } = useKalenderEinstellungen();

    const speichernUndMelden: typeof speichern = async (teil, erfolg) => {
        const neu = await speichern(teil, erfolg);
        if (neu) onSaved?.();
        return neu;
    };

    return (
        <BereichThemen reiter="kalender" ariaLabel="Themen des Kalenders" gruppen={kalenderThemen(gespeichert)} thema={thema} onThema={onThema}>
            {(offen) => {
                if (!gespeichert) return <EinstellungsKarte titel="Kalender" stand={{ laedt, fehler: ladeFehler, neuLaden: erneutLaden }} />;
                return offen === 'sichtbarkeit'
                    ? <SichtregelnKarte gespeichert={gespeichert.sichtregeln} abteilungen={abteilungen} onSpeichern={speichernUndMelden} />
                    : <AnfrageFristKarte gespeichert={gespeichert.anfrageFrist} onSpeichern={speichernUndMelden} />;
            }}
        </BereichThemen>
    );
}
