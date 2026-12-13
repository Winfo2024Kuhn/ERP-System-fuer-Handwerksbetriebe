import { HintergrundInfo, InfoAbschnitt, InfoButton } from '../../components/ui/info-button';
import type { FolderType } from './emailCenterModel';

interface Erklaerung { titel: string; hinweis: string; hintergrund: string; wirkung: string }

/**
 * Spam, Newsletter und Papierkorb: Nach 30 Tagen blendet das Programm E-Mails dort aus (Spam und Newsletter nach
 * dem Einordnen, Papierkorb nach dem Löschen). Gelöscht wird nichts, die Suche findet sie weiter.
 * „Wiederherstellen“ ist die Beschriftung des Knopfs im Papierkorb (Kopf der Mail und Sammelleiste).
 */
const NACH_30_TAGEN_AUSGEBLENDET: Partial<Record<FolderType, Erklaerung>> = {
    spam: {
        titel: 'Spam',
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
        titel: 'Newsletter',
        hinweis: 'Hier landen Werbung und Rundschreiben. Nach 30 Tagen werden sie ausgeblendet, gelöscht wird nichts.',
        hintergrund: 'Das Programm erkennt Rundschreiben an ihren Merkmalen, zum Beispiel am Abmelde-Link. Auf dem Mail-Server bleiben sie im Posteingang.',
        wirkung: 'Mit „Kein Newsletter“ kommt die E-Mail zurück in den Posteingang. Ältere findest du weiter über die Suche. '
            + 'In der Glocke tauchen Newsletter nicht auf.',
    },
    trash: {
        titel: 'Papierkorb',
        hinweis: 'Gelöschte E-Mails bleiben 30 Tage hier sichtbar. Danach werden sie ausgeblendet, das Programm löscht keine E-Mail endgültig.',
        hintergrund: 'Löschen legt die E-Mail nur im Programm in den Papierkorb. Auf dem Mail-Server bleibt sie dort, wo sie liegt.',
        wirkung: 'Mit „Wiederherstellen“ liegt die E-Mail wieder in ihrem alten Ordner. '
            + 'Ältere E-Mails findest du weiter über die Suche und kannst sie von dort wiederherstellen.',
    },
};

/**
 * Schmale Kopfzeile über der Mailliste, die erklärt, was in einem Ordner
 * besonders ist. Ordner ohne Besonderheit bekommen keine Zeile.
 */
export function OrdnerHinweis({ ordner }: { ordner: FolderType }) {
    const erklaerung = NACH_30_TAGEN_AUSGEBLENDET[ordner];
    if (erklaerung) {
        return (
            <div className="flex items-start gap-1 border-b border-slate-200 bg-slate-50 px-3 py-2 text-xs text-slate-600">
                <p className="min-w-0 self-center">{erklaerung.hinweis}</p>
                {/* -my-1: Das (i) ist höher als die Textzeile und soll die Kopfzeile nicht aufblähen. */}
                <HintergrundInfo titel={erklaerung.titel} hintergrund={erklaerung.hintergrund} wirkung={erklaerung.wirkung} className="-my-1" />
            </div>
        );
    }
    if (ordner === 'drafts') {
        return (
            <div className="flex items-center gap-1 border-b border-slate-200 px-3 py-1.5">
                <h2 className="text-xs font-semibold uppercase tracking-wide text-slate-500">Entwürfe</h2>
                <InfoButton titel="Entwürfe">
                    <InfoAbschnitt titel="Was passiert im Hintergrund?">
                        <p>Jeder Entwurf gehört dem Benutzer, der ihn angelegt hat.</p>
                    </InfoAbschnitt>
                    <InfoAbschnitt titel="Was bewirkt das?">
                        <p>Du siehst nur deine eigenen Entwürfe. Admins sehen alle. Ältere Entwürfe von vor dieser Änderung sehen weiterhin alle.</p>
                    </InfoAbschnitt>
                </InfoButton>
            </div>
        );
    }
    if (ordner === 'unassigned') {
        return (
            <div className="flex items-center gap-1 border-b border-slate-200 px-3 py-1.5">
                <h2 className="text-xs font-semibold uppercase tracking-wide text-slate-500">Nicht zugeordnet</h2>
                <InfoButton titel="Nicht zugeordnet">
                    <InfoAbschnitt titel="Was passiert im Hintergrund?">
                        <p>Eingehende Mails werden automatisch zugeordnet: einem Lieferanten, wenn die Absender-Domain zu ihm passt, sonst einem Projekt oder einer Anfrage, wenn die Absender-Adresse beim Kunden hinterlegt ist. Passen mehrere, entscheiden Stichwörter im Betreff und die KI.</p>
                    </InfoAbschnitt>
                    <InfoAbschnitt titel="Was bewirkt das?">
                        <p>Hier landen Mails von bekannten Kunden-Adressen, bei denen das nicht eindeutig ging – z. B. weil ein Kunde mehrere laufende Projekte hat. Mails von unbekannten Absendern bleiben im Posteingang. Ordne sie mit „Zuordnen“ selbst zu.</p>
                    </InfoAbschnitt>
                </InfoButton>
            </div>
        );
    }
    return null;
}
