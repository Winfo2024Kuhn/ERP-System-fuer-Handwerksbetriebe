import { AlertTriangle } from 'lucide-react';
import { HintergrundInfo } from '../../components/ui/info-button';
import { ZeilenSchild } from './ZeilenSchild';

/** Schild neben der Rechnungsnummer, wenn beim Auslesen etwas gefehlt hat. */
export function BittePruefenSchild() {
    return <ZeilenSchild ton="amber" icon={AlertTriangle}>Bitte prüfen</ZeilenSchild>;
}

/** Die Gründe vom Server, klein unter der Rechnungsnummer. */
export function PruefGruende({ gruende }: { gruende: readonly string[] }) {
    if (gruende.length === 0) return null;
    return (
        <ul aria-label="Bitte prüfen" className="mt-1 space-y-0.5 text-xs text-amber-800">
            {gruende.map(grund => <li key={grund}>{grund}</li>)}
        </ul>
    );
}

/** Zähler „N Rechnungen bitte prüfen“ über der Tabelle, mit Erklärung. Ohne Treffer unsichtbar. */
export function ZuPruefenHinweis({ anzahl }: { anzahl: number }) {
    if (anzahl === 0) return null;
    return (
        <div className="flex items-center gap-1.5 text-sm font-medium text-amber-800">
            <AlertTriangle aria-hidden className="h-4 w-4 text-amber-600" />
            <span>{anzahl === 1 ? '1 Rechnung bitte prüfen' : `${anzahl} Rechnungen bitte prüfen`}</span>
            <HintergrundInfo
                titel="Bitte prüfen"
                hintergrund="Das Programm liest Lieferanten-Rechnungen automatisch aus: aus der E-Rechnung oder per KI aus dem PDF. Fehlt dabei ein wichtiger Wert (Rechnungsnummer, Datum, Betrag, Zahlungsziel), liegt das Zahlungsziel nicht nach dem Rechnungsdatum, war sich die KI unsicher oder nennt die Rechnung eine neue, noch nicht bestätigte oder eine deaktivierte Bankverbindung, wird sie gelb markiert."
                wirkung="Es wird nichts automatisch geändert. Öffne die Rechnung, ergänze oder korrigiere die Werte und speichere. Dann verschwindet die Markierung von selbst. Eine neue oder deaktivierte Bankverbindung prüfst du telefonisch beim Lieferanten. Mit „Bankverbindung prüfen“ in der Zeile kommst du zum Reiter „Bankdaten“, dort bestätigst bzw. aktivierst du sie. Das dürfen alle, die Rechnungen genehmigen dürfen. Bezahlte Rechnungen werden nicht markiert."
            />
        </div>
    );
}
