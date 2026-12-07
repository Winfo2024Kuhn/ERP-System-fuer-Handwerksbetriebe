import { Gem } from 'lucide-react';
import { DecimalInput } from '../../components/ui/decimal-input';
import { HintergrundInfo } from '../../components/ui/info-button';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { KiHinweis, KiLiestAnzeige, KiVorschlagMarke } from '../../components/pdfDialog/KiAnzeigen';
import type { LohnPdfFelder } from './useLohnPdfFelder';

/** „KI liest die PDF …“, danach „Vorschlag der KI“ mit Erklärung, dazu ein Hinweis der KI (amber). */
function KiStand({ pdf }: { pdf: LohnPdfFelder }) {
    return (
        <>
            {pdf.kiLiest && <KiLiestAnzeige />}
            {!pdf.kiLiest && pdf.vorgeschlagen.length > 0 && (
                <div className="flex items-center gap-1 text-sm font-medium text-rose-700">
                    <Gem aria-hidden className="h-4 w-4" />
                    Vorschlag der KI
                    <HintergrundInfo
                        titel="Vorschlag der KI"
                        hintergrund="Beim Ablegen geht die PDF an die KI, die unter Einstellungen → KI-Funktionen bei „Lohnabrechnungen auslesen“ eingestellt ist. Sie sucht die Seiten des Mitarbeiters und den Bruttolohn. Gespeichert wird dabei noch nichts."
                        wirkung="Seiten und Bruttolohn sind nur ein Vorschlag. Bitte mit der PDF rechts vergleichen. Erst „Speichern“ übernimmt die Werte."
                    />
                </div>
            )}
            {!pdf.kiLiest && pdf.hinweis && <KiHinweis text={pdf.hinweis} />}
        </>
    );
}

/** Bruttolohn und (mit PDF) „Seiten für diesen Mitarbeiter“, samt Stand und Kennzeichen des KI-Vorschlags. */
export function LohnWerteFelder({ id, pdf }: { id: string; pdf: LohnPdfFelder }) {
    return (
        <div className="space-y-4">
            <KiStand pdf={pdf} />
            <div>
                <div className="flex items-center gap-1">
                    <Label htmlFor={`${id}-brutto`} className="mb-0">Bruttolohn in €</Label>
                    <HintergrundInfo
                        titel="Bruttolohn"
                        hintergrund="Der Bruttolohn steht auf der Lohnabrechnung als Gesamtbrutto. Arbeitgeberanteil zur Sozialversicherung und Berufsgenossenschaft rechnet das Programm nach den hinterlegten Sätzen selbst dazu."
                        wirkung="Der Lohn zählt ab sofort in der Erfolgsanalyse und im Stundensatz-Rechner mit."
                    />
                </div>
                <DecimalInput id={`${id}-brutto`} value={pdf.werte.bruttolohn} onChange={pdf.setzeBruttolohn}
                    placeholder="z. B. 2.879,80" error={pdf.fehler.brutto ?? undefined} className="mt-1.5" />
                {pdf.vorgeschlagen.includes('bruttolohn') && <KiVorschlagMarke />}
            </div>
            {pdf.datei && <SeitenFeld id={id} pdf={pdf} />}
        </div>
    );
}

function SeitenFeld({ id, pdf }: { id: string; pdf: LohnPdfFelder }) {
    const fehlerId = `${id}-seiten-fehler`;
    return (
        <div>
            <div className="flex items-center gap-1">
                <Label htmlFor={`${id}-seiten`} className="mb-0">Seiten für diesen Mitarbeiter</Label>
                <HintergrundInfo
                    titel="Seiten"
                    hintergrund="Beim Speichern schneidet das Programm genau diese Seiten aus der PDF aus und legt nur sie bei diesem Mitarbeiter ab."
                    wirkung="Die Seiten der Kollegen werden hier nicht gespeichert. Für alle Mitarbeiter auf einmal gibt es unter Firma → Steuerberater → „Lohnabrechnungen im System“ den Knopf „Sammel-PDF zuordnen“."
                />
            </div>
            <div className="mt-1.5 flex items-center gap-2">
                <Input id={`${id}-seiten`} value={pdf.werte.seiten} onChange={e => pdf.setzeSeiten(e.target.value)}
                    placeholder="z. B. 1 oder 1-2" maxLength={50} className="w-40"
                    aria-invalid={pdf.fehler.seiten ? true : undefined} aria-describedby={pdf.fehler.seiten ? fehlerId : undefined} />
                {pdf.seitenGesamt != null && <span className="text-sm text-slate-600 tabular-nums">von {pdf.seitenGesamt} {pdf.seitenGesamt === 1 ? 'Seite' : 'Seiten'}</span>}
            </div>
            {pdf.fehler.seiten && <p id={fehlerId} role="alert" className="mt-1 text-sm text-rose-700">{pdf.fehler.seiten}</p>}
            {pdf.vorgeschlagen.includes('seiten') && <KiVorschlagMarke />}
        </div>
    );
}
