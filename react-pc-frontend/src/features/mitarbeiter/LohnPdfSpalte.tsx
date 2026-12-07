import { useRef, type ReactNode } from 'react';
import { FileText, RefreshCw } from 'lucide-react';
import { PdfAblageFeld, PdfDateiEingabe } from '../../components/PdfAblageFeld';
import { PdfEinbettung } from '../../components/PdfEinbettung';
import { Button } from '../../components/ui/button';
import { usePdfAdresse } from '../../hooks/usePdfAdresse';

export const PDF_AUSWAHL_NAME = 'PDF der Lohnabrechnung auswählen';
const ABLAGE_HINWEIS = 'Auch die Sammel-PDF vom Steuerberater mit allen Mitarbeitern, bis 20 MB. Zum Auslesen geht die PDF an die KI.';

interface Props {
    /** Was rechts gezeigt wird: gewählte Datei, Adresse der gespeicherten PDF oder nichts (dann die Ablage). */
    quelle: File | string | null;
    dateiname: string | null;
    sprungSeite: number | null;
    drueber: boolean;
    gesperrt: boolean;
    dateiFehler: string | null;
    onDatei: (datei: File) => void;
    /** „Andere PDF“ über der Vorschau anbieten (öffnet die Dateiauswahl). */
    mitAndererPdf: boolean;
    /** Weitere Knöpfe über der Vorschau, z. B. „PDF entfernen“ oder „PDF ersetzen“. */
    kopfAktionen: ReactNode;
    /** Zusätzliche Knöpfe in der Ablage, z. B. „Bisherige PDF behalten“. */
    ablageZusatz?: ReactNode;
    /** Satz unter „PDF hierher ziehen“; sagt immer, dass die PDF zum Auslesen an die KI geht. */
    ablageHinweis?: string;
    /** Beschriftung der Dateiauswahl für Vorleser. */
    auswahlName?: string;
}

/** Rechte Spalte im Lohnabrechnungs-Dialog: Ablage für die PDF oder ihre Vorschau mit Dateiname und Aktionen. */
export function LohnPdfSpalte({ quelle, dateiname, sprungSeite, drueber, gesperrt, dateiFehler, onDatei, mitAndererPdf, kopfAktionen, ablageZusatz,
    ablageHinweis = ABLAGE_HINWEIS, auswahlName = PDF_AUSWAHL_NAME }: Props) {
    const eingabe = useRef<HTMLInputElement>(null);
    if (!quelle) {
        return (
            <PdfAblageFeld beschriftung={auswahlName} hinweis={ablageHinweis} drueber={drueber} gesperrt={gesperrt}
                fehler={dateiFehler} onDatei={onDatei}>
                {ablageZusatz}
            </PdfAblageFeld>
        );
    }
    return (
        <div className="flex h-full min-h-[24rem] flex-col gap-2">
            <div className="flex flex-wrap items-center gap-2">
                <FileText aria-hidden className="h-4 w-4 shrink-0 text-slate-500" />
                <span className="min-w-0 flex-1 break-all text-sm font-medium text-slate-800">{dateiname ?? 'Lohnabrechnung.pdf'}</span>
                <PdfDateiEingabe ref={eingabe} beschriftung={auswahlName} onDatei={onDatei} />
                <div className="flex shrink-0 items-center gap-1">
                    {mitAndererPdf && (
                        <Button variant="outline" size="sm" disabled={gesperrt} onClick={() => eingabe.current?.click()}>
                            <RefreshCw aria-hidden className="h-4 w-4" />
                            Andere PDF
                        </Button>
                    )}
                    {kopfAktionen}
                </div>
            </div>
            {dateiFehler && <p role="alert" className="text-sm text-rose-700">{dateiFehler}</p>}
            <div className="relative min-h-0 flex-1 overflow-hidden rounded-lg border border-slate-200 bg-slate-800">
                <PdfVorschau quelle={quelle} sprungSeite={sprungSeite} />
                {drueber && (
                    // Liegt über dem iframe, damit das Ablegen bei uns ankommt und nicht im PDF-Fenster.
                    <div className="absolute inset-0 flex items-center justify-center rounded-lg border-2 border-dashed border-rose-400 bg-rose-50/95 text-sm font-semibold text-rose-700">
                        PDF loslassen, um sie zu ersetzen
                    </div>
                )}
            </div>
        </div>
    );
}

function PdfVorschau({ quelle, sprungSeite }: { quelle: File | string; sprungSeite: number | null }) {
    const { url, fehler } = usePdfAdresse(quelle);
    return <PdfEinbettung url={url} fehler={fehler} seite={sprungSeite} />;
}
