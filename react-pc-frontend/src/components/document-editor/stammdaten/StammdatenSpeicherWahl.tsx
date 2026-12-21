import { FilePen, FilePlus } from 'lucide-react';
import { SegmentAuswahl } from '../../ui/segment-auswahl';
import { HintergrundInfo } from '../../ui/info-button';

/** „ändern“ überschreibt den gespeicherten Eintrag, „neu“ legt einen zusätzlichen an. */
export type StammdatenModus = 'aendern' | 'neu';

const TEXTE = {
    leistung: { aendern: 'Gespeicherte Leistung überschreiben', neu: 'Als neue Leistung speichern' },
    textbaustein: { aendern: 'Gespeicherten Textbaustein überschreiben', neu: 'Als neuen Textbaustein speichern' },
} as const;

interface StammdatenSpeicherWahlProps {
    art: keyof typeof TEXTE;
    modus: StammdatenModus;
    onModus: (modus: StammdatenModus) => void;
    /** Grund, warum „ändern“ nicht geht (z. B. Text stammt aus keinem gespeicherten Textbaustein). */
    aendernGesperrt?: string | null;
    /** Während des Speicherns: keine Umschaltung. */
    gesperrt?: boolean;
}

const WAEHREND_SPEICHERN = 'Wird gerade gespeichert.';

/**
 * Gemeinsame Wahl für „In Stammdaten speichern“ aus dem Dokumenteditor –
 * für Leistungen und Textbausteine gleich aufgebaut, mit Info-Knopf daneben.
 */
export function StammdatenSpeicherWahl({ art, modus, onModus, aendernGesperrt, gesperrt = false }: StammdatenSpeicherWahlProps) {
    const texte = TEXTE[art];
    return (
        <div className="flex flex-wrap items-center gap-2">
            <SegmentAuswahl
                beschriftung="Wie speichern?"
                wert={modus}
                onChange={(wert) => onModus(wert as StammdatenModus)}
                optionen={[
                    { wert: 'aendern', text: texte.aendern, symbol: FilePen, gesperrt: gesperrt ? WAEHREND_SPEICHERN : aendernGesperrt ?? null },
                    { wert: 'neu', text: texte.neu, symbol: FilePlus, gesperrt: gesperrt ? WAEHREND_SPEICHERN : null },
                ]}
            />
            <HintergrundInfo
                titel="Was heißt „in Stammdaten speichern“?"
                hintergrund="Die Leistung bzw. der Textbaustein wird in deinen Stammdaten gespeichert. „Überschreiben“ ersetzt den gespeicherten Eintrag, „neu“ legt einen zusätzlichen an und lässt den alten stehen."
                wirkung="Beim nächsten Einfügen erscheint der neue Stand. Angebote und Rechnungen, die es schon gibt, bleiben unverändert, auch dieses Dokument."
            />
        </div>
    );
}
