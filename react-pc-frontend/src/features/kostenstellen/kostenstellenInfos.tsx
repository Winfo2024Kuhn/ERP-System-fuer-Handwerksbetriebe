import { HintergrundInfo } from '../../components/ui/info-button';

const WIRKUNG_BETRAEGE = 'Die Seite wertet nur aus, hier wird nichts gebucht oder geändert. Belege aus „Kasse“ und „Belege“ erscheinen nur bei '
    + 'Benutzern, die Belege sehen dürfen. Die Summen können sich deshalb je Benutzer unterscheiden.';

/** Info neben „Kosten im Zeitraum“: welche Beträge zählen. `uebersicht` formuliert für alle Kostenstellen. */
export function BetraegeInfo({ uebersicht = false }: { uebersicht?: boolean }) {
    return (
        <HintergrundInfo
            titel="Welche Beträge zählen hier?"
            hintergrund={uebersicht
                ? 'Gezählt werden Lieferantenrechnungen und Belege aus „Kasse“ und „Belege“, die einer Kostenstelle zugeordnet sind. '
                    + 'Es zählt der Nettobetrag. Bei aufgeteilten Rechnungen zählt nur der Anteil der jeweiligen Kostenstelle, '
                    + 'bei Belegen mit Privatanteil nur der Firmenanteil. Eingenommenes Bargeld zählt nicht.'
                : 'Gezählt werden Lieferantenrechnungen und Belege aus „Kasse“ und „Belege“, die dieser Kostenstelle zugeordnet sind. '
                    + 'Es zählt der Nettobetrag. Bei aufgeteilten Rechnungen zählt nur der Anteil dieser Kostenstelle, '
                    + 'bei Belegen mit Privatanteil nur der Firmenanteil. Eingenommenes Bargeld zählt nicht.'}
            wirkung={WIRKUNG_BETRAEGE}
        />
    );
}

/** Info neben „Vorjahr“. */
export function VorjahrInfo() {
    return (
        <HintergrundInfo
            titel="Womit wird verglichen?"
            hintergrund="Verglichen wird derselbe Zeitraum im Vorjahr: das ganze Jahr oder der gewählte Monat."
            wirkung="Ein Pfeil nach oben heißt, dass die Kosten gegenüber dem Vorjahr gestiegen sind."
        />
    );
}

/** Info im Kopf der Buchungsliste (einmal, nicht je Zeile). */
export function StreckungInfo() {
    return (
        <HintergrundInfo
            titel="Kosten über mehrere Jahre verteilt"
            hintergrund={'Manche Kosten wurden bei der Zuordnung auf mehrere Jahre verteilt, zum Beispiel eine Zertifizierung, '
                + 'die drei Jahre gilt. Solche Buchungen erscheinen in jedem Jahr der Laufzeit mit ihrem Jahresanteil.'}
            wirkung={'In den Summen zählt nur der Jahresanteil. Der Rechnungsbetrag selbst bleibt unverändert. '
                + 'Beim Monatsfilter zählt der Monat des Rechnungsdatums.'}
        />
    );
}
