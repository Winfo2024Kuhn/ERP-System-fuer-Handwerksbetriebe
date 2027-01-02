import type { ReactNode } from 'react';
import { WarnHinweis } from '../pdfDialog/WarnHinweis';
import { HintergrundInfo } from '../ui/info-button';

const HINTERGRUND = 'Beim erneuten Auslesen sucht das Programm jede Position wieder. Was es sicher erkennt, behält Projekt und Menge. Hat sich Menge oder Preis geändert oder passen mehrere Zeilen, rät es nicht.';
const WIRKUNG = 'Die gebuchten Beträge bleiben, wie sie waren, bis du speicherst. Solange eine Position kein Projekt hat, steht ihr Werkstoffzeugnis bei den Projekten dieser Rechnung als offen.';

/** Die Rechnung wurde neu ausgelesen und ist neu aufzuteilen. Der Satz kommt fertig vom Server. */
export function NeuAufteilenHinweis({ text, aktion }: { text: string; aktion?: ReactNode }) {
    return <WarnHinweis ansage text={text} info={<HintergrundInfo titel="Neu aufteilen" hintergrund={HINTERGRUND} wirkung={WIRKUNG} />} aktion={aktion} />;
}
