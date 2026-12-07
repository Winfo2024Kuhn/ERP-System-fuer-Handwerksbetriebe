import { X } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { useDateiAblage } from '../../hooks/useDateiAblage';
import { KiHinweis, KiLiestAnzeige } from '../../components/pdfDialog/KiAnzeigen';
import { PdfDialogRahmen } from '../../components/pdfDialog/PdfDialogRahmen';
import { jahrOptionenNachtrag, monatOptionenNachtrag } from '../mitarbeiter/lohnNachtragen';
import { PdfSpalte } from '../../components/pdfDialog/PdfSpalte';
import { ZeitraumFelder } from '../mitarbeiter/ZeitraumFelder';
import { SammelZeilen } from './SammelZeilen';
import { speichernText } from './sammelZuordnung';
import { useSammelZuordnen } from './useSammelZuordnen';

interface Props {
    heute?: Date;
    onGespeichert: () => void;
    onSchliessen: () => void;
}

const ABLAGE_HINWEIS = 'Die PDF vom Steuerberater mit den Abrechnungen aller Mitarbeiter, bis 20 MB. Zum Auslesen geht die PDF an die KI.';

/**
 * „Sammel-PDF zuordnen“ (Firma → Steuerberater): eine PDF mit allen Lohnabrechnungen eines Monats ablegen,
 * die KI schlägt je Abrechnung Mitarbeiter, Seiten und Bruttolohn vor, gespeichert wird alles zusammen.
 * Gleicher Rahmen und gleiche PDF-Spalte wie beim Nachtragen einer einzelnen Lohnabrechnung.
 */
export function SammelZuordnenDialog({ heute = new Date(), onGespeichert, onSchliessen }: Props) {
    const s = useSammelZuordnen({ heute, onGespeichert, onSchliessen });
    const { drueber } = useDateiAblage({ aktiv: true, gesperrt: s.sendet, onDatei: s.waehleDatei });

    return (
        <PdfDialogRahmen
            titel="Sammel-PDF zuordnen"
            beschreibung="Alle Lohnabrechnungen eines Monats auf einmal ablegen. Jeder Mitarbeiter bekommt nur seine Seiten."
            sendet={s.sendet}
            sperrgrund={s.sperrgrund}
            onSpeichern={s.speichern}
            onSchliessen={onSchliessen}
            speichernText={speichernText(s.pruefung.speicherbar.length)}
            formular={id => (
                <>
                    <ZeitraumFelder id={id} vorgeschlagen={s.zeitraum.vorgeschlagen}
                        monat={{ wert: s.zeitraum.monat, optionen: monatOptionenNachtrag(Number(s.zeitraum.jahr), heute), onWahl: monat => s.waehleZeitraum({ monat }) }}
                        jahr={{ wert: s.zeitraum.jahr, optionen: jahrOptionenNachtrag(heute), onWahl: jahr => s.waehleZeitraum({ jahr }) }} />
                    {s.kiLiest && <KiLiestAnzeige />}
                    {!s.kiLiest && s.hinweis && <KiHinweis text={s.hinweis} />}
                    {!s.datei && <p className="text-sm text-slate-600">Legen Sie die Sammel-PDF rechts ab. Danach steht hier je Mitarbeiter eine Zeile.</p>}
                    {s.datei && !s.kiLiest && <SammelZeilen id={id} s={s} />}
                </>
            )}
            pdfSpalte={
                <PdfSpalte
                    ersatzName="Sammel-PDF.pdf"
                    quelle={s.datei}
                    dateiname={s.datei?.name ?? null}
                    sprungSeite={s.sprungSeite}
                    drueber={drueber}
                    gesperrt={s.sendet}
                    dateiFehler={s.dateiFehler}
                    onDatei={s.waehleDatei}
                    ablageHinweis={ABLAGE_HINWEIS}
                    auswahlName="Sammel-PDF auswählen"
                    mitAndererPdf
                    kopfAktionen={
                        <Button variant="ghost" size="sm" aria-label="PDF entfernen" title="PDF entfernen" disabled={s.sendet}
                            onClick={() => s.waehleDatei(null)}>
                            <X aria-hidden className="h-4 w-4" />
                        </Button>
                    }
                />
            }
        />
    );
}
