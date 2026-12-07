import { useState } from 'react';
import { Replace, X } from 'lucide-react';
import { PdfDialogRahmen } from '../../../components/pdfDialog/PdfDialogRahmen';
import { PdfSpalte } from '../../../components/pdfDialog/PdfSpalte';
import { Button } from '../../../components/ui/button';
import { useDateiAblage } from '../../../hooks/useDateiAblage';
import { bescheidPdfUrl } from './bgBeitragApi';
import { BgBescheidFelder } from './BgBescheidFelder';
import type { BgBescheid } from './bgBeitragTypen';
import { useBgBescheidFormular, type BgDialogModus } from './useBgBescheidFormular';

export type { BgDialogModus } from './useBgBescheidFormular';

interface Props {
    modus: BgDialogModus;
    heute?: Date;
    onGespeichert: (bescheid: BgBescheid) => void;
    onSchliessen: () => void;
}

const PDF_TEXTE = {
    auswahlName: 'PDF des Bescheids auswählen',
    ablageHinweis: 'Den Beitragsbescheid der Berufsgenossenschaft als PDF, bis 20 MB.',
    ersatzName: 'BG-Bescheid.pdf',
};

/**
 * „BG-Bescheid eintragen“ bzw. „korrigieren“: links Jahr, Beitrag und Lohnsumme, rechts die PDF.
 * Beim Korrigieren ist eine neue PDF freiwillig; der bisherige Stand bleibt als frühere Fassung.
 */
export function BgBescheidDialog({ modus, heute = new Date(), onGespeichert, onSchliessen }: Props) {
    const f = useBgBescheidFormular({ modus, heute, onGespeichert, onSchliessen });
    const [ersetzen, setErsetzen] = useState(false);
    const { drueber } = useDateiAblage({ aktiv: true, gesperrt: f.sendet, onDatei: f.waehleDatei });
    const bisherige = f.bescheid ? bescheidPdfUrl(f.bescheid.id) : null;
    const quelle = f.datei ?? (ersetzen ? null : bisherige);
    const zurueck = () => { f.waehleDatei(null); setErsetzen(false); };

    return (
        <PdfDialogRahmen
            titel={f.bescheid ? 'BG-Bescheid korrigieren' : 'BG-Bescheid eintragen'}
            beschreibung={f.bescheid
                ? 'Beitrag, Lohnsumme oder PDF korrigieren, z. B. nach einem Korrekturbescheid.'
                : 'Den Beitragsbescheid der Berufsgenossenschaft ablegen und Beitrag und Lohnsumme daraus eintragen.'}
            sendet={f.sendet}
            sperrgrund={f.sperrgrund}
            onSpeichern={f.speichern}
            onSchliessen={onSchliessen}
            speichernText="Bescheid speichern"
            formular={id => <BgBescheidFelder id={id} f={f} heute={heute} />}
            pdfSpalte={
                <PdfSpalte
                    {...PDF_TEXTE}
                    quelle={quelle}
                    dateiname={f.datei?.name ?? f.bescheid?.pdfName ?? null}
                    sprungSeite={null}
                    drueber={drueber}
                    gesperrt={f.sendet}
                    dateiFehler={f.fehler.datei ?? null}
                    onDatei={f.waehleDatei}
                    mitAndererPdf={!!f.datei}
                    ablageZusatz={bisherige && (
                        <Button variant="ghost" size="sm" disabled={f.sendet} onClick={zurueck}>Bisherige PDF behalten</Button>
                    )}
                    kopfAktionen={f.datei ? (
                        <Button variant="ghost" size="sm" aria-label="PDF entfernen" title="PDF entfernen" disabled={f.sendet} onClick={zurueck}>
                            <X aria-hidden className="h-4 w-4" />
                        </Button>
                    ) : (
                        <Button variant="outline" size="sm" disabled={f.sendet} onClick={() => setErsetzen(true)}>
                            <Replace aria-hidden className="h-4 w-4" />
                            PDF ersetzen
                        </Button>
                    )}
                />
            }
        />
    );
}
