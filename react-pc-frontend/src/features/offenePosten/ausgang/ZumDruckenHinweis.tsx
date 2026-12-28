import { Printer } from 'lucide-react';
import { HintergrundInfo } from '../../../components/ui/info-button';

/** Zähler „N Mahnungen zum Drucken“ über der Tabelle, mit Erklärung. Ohne Treffer unsichtbar. */
export function ZumDruckenHinweis({ anzahl }: { anzahl: number }) {
    if (anzahl === 0) return null;
    return (
        <div className="flex items-center gap-1.5 text-sm font-medium text-amber-800">
            <Printer aria-hidden className="h-4 w-4 text-amber-600" />
            <span>{anzahl === 1 ? '1 Mahnung zum Drucken' : `${anzahl} Mahnungen zum Drucken`}</span>
            <HintergrundInfo
                titel="Nicht versendet"
                hintergrund="Für diesen Kunden ist keine E-Mail-Adresse hinterlegt. Das Programm legt die Mahnung deshalb nur an und verschickt nichts. Bis du ihn als gedruckt bestätigst, bekommt der Brief bei jedem Drucken das heutige Datum, die aktuelle Anschrift und eine neue Zahlungsfrist."
                wirkung="Die nächste Mahnstufe kommt erst, wenn du diese gedruckt hast. Der Abstand zählt ab dem Druckdatum. Trägst du beim Kunden eine E-Mail-Adresse ein, geht die nächste Stufe wieder per E-Mail raus."
            />
        </div>
    );
}
