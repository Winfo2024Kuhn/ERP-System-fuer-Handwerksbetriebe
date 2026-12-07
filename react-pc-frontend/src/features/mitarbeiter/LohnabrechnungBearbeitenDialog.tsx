import { useState } from 'react';
import { History, Replace, X } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { HintergrundInfo } from '../../components/ui/info-button';
import { useDateiAblage } from '../../hooks/useDateiAblage';
import { formatDatumUhrzeit, monatsName } from '../../lib/datum';
import { FruehereFassungen } from './FruehereFassungen';
import { PdfDialogRahmen } from '../../components/pdfDialog/PdfDialogRahmen';
import { LohnKopfFelder } from './LohnKopfFelder';
import { PdfSpalte } from '../../components/pdfDialog/PdfSpalte';
import { LohnWerteFelder } from './LohnWerteFelder';
import type { LohnFassung, Lohnabrechnung } from './mitarbeiterTypen';
import { LOHN_PDF_SPALTE } from './lohnNachtragen';
import { useLohnBearbeiten } from './useLohnBearbeiten';

interface Props {
    lohnabrechnung: Lohnabrechnung;
    onGespeichert: () => void;
    onSchliessen: () => void;
}

function PdfErsetzenInfo() {
    return (
        <HintergrundInfo
            titel="PDF ersetzen"
            hintergrund="Die neue PDF wird die aktuelle Fassung. Die bisherige PDF und der bisherige Bruttolohn bleiben als frühere Fassung gespeichert."
            wirkung="Gelöscht wird nichts. Mitarbeiter, Monat und Jahr bleiben gleich. Ein geänderter Bruttolohn zählt sofort in der Erfolgsanalyse und im Stundensatz-Rechner."
        />
    );
}

/**
 * „Lohnabrechnung bearbeiten“ (Stift in der Liste): Bruttolohn korrigieren und die PDF ersetzen,
 * auch bei Abrechnungen vom Steuerberater. Mitarbeiter, Monat und Jahr sind gesperrt. Gelöscht wird nichts:
 * der bisherige Stand bleibt als frühere Fassung, die man unter dem Formular wieder ansehen kann.
 */
export function LohnabrechnungBearbeitenDialog({ lohnabrechnung: la, onGespeichert, onSchliessen }: Props) {
    const b = useLohnBearbeiten({ lohnabrechnung: la, onGespeichert, onSchliessen });
    const [ersetzen, setErsetzen] = useState(false);
    const [fassung, setFassung] = useState<LohnFassung | null>(null);
    const { drueber } = useDateiAblage({ aktiv: true, gesperrt: b.sendet, onDatei: b.pdf.waehleDatei });
    const bisherige = la.hatPdf && la.downloadUrl ? la.downloadUrl : null;
    // Eine neu abgelegte PDF geht vor; sonst eine angesehene frühere Fassung, sonst die aktuelle PDF.
    const alteFassung = b.pdf.datei ? null : fassung;
    const quelle = b.pdf.datei ?? alteFassung?.downloadUrl ?? (ersetzen ? null : bisherige);
    const dateiname = b.pdf.datei?.name ?? (alteFassung ? alteFassung.originalDateiname : la.originalDateiname);
    const zurueckZurBisherigen = () => {
        b.pdf.waehleDatei(null);
        setErsetzen(false);
    };
    const zeigeFassung = (f: LohnFassung) => {
        setFassung(f);
        setErsetzen(false);
    };

    return (
        <PdfDialogRahmen
            speichernText="Lohnabrechnung speichern"
            titel="Lohnabrechnung bearbeiten"
            beschreibung="Bruttolohn korrigieren oder die PDF ersetzen. Mitarbeiter, Monat und Jahr bleiben gleich."
            sendet={b.sendet}
            sperrgrund={b.sperrgrund}
            onSpeichern={b.speichern}
            onSchliessen={onSchliessen}
            formular={id => (
                <>
                    <LohnKopfFelder
                        id={id}
                        mitarbeiterFest={{ id: la.mitarbeiterId, name: la.mitarbeiterName }}
                        mitarbeiterId={String(la.mitarbeiterId)}
                        monat={{ wert: String(la.monat), optionen: [{ value: String(la.monat), label: monatsName(la.monat) }], gesperrt: true, onWahl: () => {} }}
                        jahr={{ wert: String(la.jahr), optionen: [{ value: String(la.jahr), label: String(la.jahr) }], gesperrt: true, onWahl: () => {} }}
                    />
                    <LohnWerteFelder id={id} pdf={b.pdf} />
                    <FruehereFassungen lohnabrechnungId={la.id} anzahl={la.anzahlFassungen ?? 0}
                        angezeigtId={alteFassung?.id ?? null} onAnsehen={zeigeFassung} />
                </>
            )}
            pdfSpalte={
                <PdfSpalte
                    {...LOHN_PDF_SPALTE}
                    quelle={quelle}
                    dateiname={dateiname}
                    sprungSeite={b.pdf.sprungSeite}
                    drueber={drueber}
                    gesperrt={b.sendet}
                    dateiFehler={b.pdf.fehler.datei}
                    onDatei={b.pdf.waehleDatei}
                    ablageZusatz={bisherige && (
                        <Button variant="ghost" size="sm" disabled={b.sendet} onClick={zurueckZurBisherigen}>Bisherige PDF behalten</Button>
                    )}
                    mitAndererPdf={!!b.pdf.datei}
                    kopfAktionen={b.pdf.datei ? (
                        <Button variant="ghost" size="sm" aria-label="Neue PDF verwerfen" title="Neue PDF verwerfen" disabled={b.sendet}
                            onClick={zurueckZurBisherigen}>
                            <X aria-hidden className="h-4 w-4" />
                        </Button>
                    ) : alteFassung ? (
                        <>
                            <span className="flex items-center gap-1 rounded bg-slate-100 px-2 py-1 text-xs font-medium text-slate-700">
                                <History aria-hidden className="h-3.5 w-3.5" />
                                Frühere Fassung vom {formatDatumUhrzeit(alteFassung.ersetztAm)}
                            </span>
                            <Button variant="outline" size="sm" onClick={() => setFassung(null)}>Zur aktuellen PDF</Button>
                        </>
                    ) : (
                        <>
                            <Button variant="outline" size="sm" disabled={b.sendet} onClick={() => setErsetzen(true)}>
                                <Replace aria-hidden className="h-4 w-4" />
                                PDF ersetzen
                            </Button>
                            <PdfErsetzenInfo />
                        </>
                    )}
                />
            }
        />
    );
}
