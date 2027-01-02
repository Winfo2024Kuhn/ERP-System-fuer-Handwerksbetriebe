import { InfoAbschnitt, InfoButton } from '../../components/ui/info-button';
import type { FolderType } from './emailCenterModel';
import { ordnerName } from './emailOrdner';
import { hatLeseStatus } from './listenAnsicht';

interface Erklaerung { hinweis?: string; hintergrund: string; wirkung: string }

/**
 * Was in einem Ordner besonders ist; die übrigen Ordner haben keinen Eintrag.
 *
 * Spam, Newsletter und Papierkorb: Nach 30 Tagen blendet das Programm E-Mails dort aus (Spam und Newsletter nach
 * dem Einordnen, Papierkorb nach dem Löschen). Gelöscht wird nichts, die Suche findet sie weiter.
 * „Wiederherstellen“ ist die Beschriftung des Knopfs im Papierkorb (Kopf der Mail und Sammelleiste).
 */
const ERKLAERUNGEN: Partial<Record<FolderType, Erklaerung>> = {
    spam: {
        hinweis: 'Hier landet, was als Spam erkannt oder von dir so markiert wurde. Nach 30 Tagen werden E-Mails hier ausgeblendet, gelöscht wird nichts.',
        hintergrund: 'Das Programm sortiert verdächtige E-Mails hierher und verschiebt sie auch auf dem Mail-Server in den Spam-Ordner, '
            + 'sofern ein Admin das beim Postfach nicht ausgeschaltet hat (Einstellungen → E-Mail → Postfächer). '
            + 'E-Mails von gesperrten Absendern kommen ebenfalls hierher. '
            + 'E-Mails, die zu einem Projekt, einer Anfrage oder einem Lieferanten gehören, kommen nie in den Spam.',
        wirkung: 'Mit „Kein Spam“ kommt die E-Mail zurück in den Posteingang, und eine Sperre des Absenders wird aufgehoben. '
            + 'Trägst du den Absender als Kunden oder Lieferanten ein, kommen seine automatisch aussortierten E-Mails von selbst zurück. '
            + 'Ältere E-Mails findest du weiter über die Suche.',
    },
    newsletter: {
        hinweis: 'Hier landen Werbung und Rundschreiben. Nach 30 Tagen werden sie ausgeblendet, gelöscht wird nichts.',
        hintergrund: 'Das Programm erkennt Rundschreiben an ihren Merkmalen, zum Beispiel am Abmelde-Link. Auf dem Mail-Server bleiben sie im Posteingang.',
        wirkung: 'Mit „Kein Newsletter“ kommt die E-Mail zurück in den Posteingang. Ältere findest du weiter über die Suche. '
            + 'In der Glocke tauchen Newsletter nicht auf.',
    },
    trash: {
        hinweis: 'Gelöschte E-Mails bleiben 30 Tage hier sichtbar. Danach werden sie ausgeblendet, das Programm löscht keine E-Mail endgültig.',
        hintergrund: 'Löschen legt die E-Mail nur im Programm in den Papierkorb. Auf dem Mail-Server bleibt sie dort, wo sie liegt.',
        wirkung: 'Mit „Wiederherstellen“ liegt die E-Mail wieder in ihrem alten Ordner. '
            + 'Ältere E-Mails findest du weiter über die Suche und kannst sie von dort wiederherstellen.',
    },
    drafts: {
        hintergrund: 'Jeder Entwurf gehört dem Benutzer, der ihn angelegt hat.',
        wirkung: 'Du siehst nur deine eigenen Entwürfe. Admins sehen alle. Ältere Entwürfe von vor dieser Änderung sehen weiterhin alle.',
    },
    unassigned: {
        hintergrund: 'Eingehende Mails werden automatisch zugeordnet: einem Lieferanten, wenn die Absender-Domain zu ihm passt, '
            + 'sonst einem Projekt oder einer Anfrage, wenn die Absender-Adresse beim Kunden hinterlegt ist. '
            + 'Passen mehrere, entscheiden Stichwörter im Betreff und die KI.',
        wirkung: 'Hier landen Mails von bekannten Kunden-Adressen, bei denen das nicht eindeutig ging, z. B. weil ein Kunde mehrere '
            + 'laufende Projekte hat. Mails von unbekannten Absendern bleiben im Posteingang. Ordne sie mit „Zuordnen“ selbst zu.',
    },
};

/** Das eine (i) über der Mail-Liste: was im Ordner besonders ist, für wen „gelesen“ gilt und was „E-Mails abrufen“ tut. */
export function EmailOrdnerInfo({ ordner }: { ordner: FolderType }) {
    const erklaerung = ERKLAERUNGEN[ordner];
    return (
        <InfoButton titel={ordnerName(ordner)} breit>
            {erklaerung?.hinweis && <p>{erklaerung.hinweis}</p>}
            {erklaerung && (
                <>
                    <InfoAbschnitt titel="Was passiert im Hintergrund?"><p>{erklaerung.hintergrund}</p></InfoAbschnitt>
                    <InfoAbschnitt titel="Was bewirkt das?"><p>{erklaerung.wirkung}</p></InfoAbschnitt>
                </>
            )}
            {hatLeseStatus(ordner) && (
                <InfoAbschnitt titel="Gelesen gilt nur für dich">
                    <p>
                        Das Programm merkt sich für jeden Benutzer einzeln, welche E-Mails er schon geöffnet hat.
                        Öffnest du eine Mail oder wählst „Alle als gelesen markieren“, ist sie nur bei dir gelesen.
                        Für deine Kollegen bleibt sie fett, und ihre Glocke meldet sie weiter, bis sie sie selbst öffnen.
                        Gesendete Mails gelten immer als gelesen.
                    </p>
                </InfoAbschnitt>
            )}
            <InfoAbschnitt titel="E-Mails abrufen">
                <p>
                    Das Programm fragt deine Postfächer ungefähr jede Minute ab. Mit dem Knopf neben der Suche passiert das sofort.
                    Auf dem Mail-Server wird dabei nichts gelöscht.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}
