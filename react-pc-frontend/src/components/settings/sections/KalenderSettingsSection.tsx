import { Button } from '../../ui/button';
import { SectionLoading } from '../settingsUi';
import { AnfrageFristKarte } from './kalender/AnfrageFristKarte';
import { SichtregelnKarte } from './kalender/SichtregelnKarte';
import { useKalenderEinstellungen } from './kalender/useKalenderEinstellungen';

/**
 * Reiter „Kalender“ (nur Admin): Rückmelde-Termine für Website-Anfragen und
 * wer welche Arten von Einträgen sieht. Beide Karten speichern über
 * `PUT /api/kalender/einstellungen` und lassen den Teil der anderen unverändert.
 */
export function KalenderSettingsSection({ onSaved }: { onSaved?: () => void }) {
    const { gespeichert, abteilungen, laedt, ladeFehler, erneutLaden, speichern } = useKalenderEinstellungen();

    if (laedt) return <SectionLoading />;
    if (ladeFehler || !gespeichert) {
        return (
            <div role="alert" className="flex flex-wrap items-center gap-3 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-800">
                {ladeFehler || 'Die Kalender-Einstellungen konnten nicht geladen werden.'}
                <Button variant="outline" size="sm" onClick={erneutLaden}>Erneut laden</Button>
            </div>
        );
    }

    const speichernUndMelden: typeof speichern = async (teil, erfolg) => {
        const neu = await speichern(teil, erfolg);
        if (neu) onSaved?.();
        return neu;
    };

    return (
        <div className="space-y-6">
            <AnfrageFristKarte gespeichert={gespeichert.anfrageFrist} onSpeichern={speichernUndMelden} />
            <SichtregelnKarte gespeichert={gespeichert.sichtregeln} abteilungen={abteilungen} onSpeichern={speichernUndMelden} />
        </div>
    );
}
