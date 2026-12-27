import { InfoAbschnitt, InfoButton } from '../../components/ui/info-button';
import { kalenderHinweis, type RegelStand } from './tagSperre';

/** Seitenkopf des Zeitkalenders mit kurzer Anleitung. */
export function ZeitkalenderKopf({ stand }: { stand: RegelStand }) {
    return (
        <div className="flex flex-col md:flex-row justify-between gap-4 md:items-end mb-8">
            <div>
                <p className="text-sm font-semibold text-rose-600 uppercase tracking-wide">
                    Personalmanagement
                </p>
                <h1 className="text-3xl font-bold text-slate-900">
                    ZEITERFASSUNG KALENDER
                </h1>
                <p className="text-slate-500 mt-1 flex items-center gap-1">
                    {kalenderHinweis(stand)}
                    <InfoButton titel="Tipps zur Bedienung">
                        <InfoAbschnitt titel="Was passiert im Hintergrund?">
                            <p>Du kannst mehrere Tage auf einmal markieren: Mit gedrückter Maustaste über die Tage ziehen – oder den ersten Tag anklicken und den letzten mit gedrückter Umschalttaste anklicken.</p>
                        </InfoAbschnitt>
                        <InfoAbschnitt titel="Was bewirkt das?">
                            {stand.istAdmin
                                ? <p>Rechtsklick auf einen Tag oder die Markierung bucht Urlaub, Krankheit, Fortbildung oder Zeitausgleich für alle markierten Arbeitstage. Tage ohne Soll-Stunden (z. B. freie Samstage, Feiertage) werden übersprungen.</p>
                                : <p>Abwesenheiten trägt ein Admin ein. Deinen Urlaub beantragst du unter „Urlaubsanträge“.</p>}
                            {!stand.istAdmin && stand.regel?.nurHeute && (
                                <p>Zeiten von anderen Tagen ändert ein Admin. Er kann das unter Einstellungen → Zeiterfassung umstellen.</p>
                            )}
                        </InfoAbschnitt>
                    </InfoButton>
                </p>
            </div>
        </div>
    );
}
