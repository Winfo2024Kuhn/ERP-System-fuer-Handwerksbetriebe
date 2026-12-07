import { X } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { useDateiAblage } from '../../hooks/useDateiAblage';
import { PdfDialogRahmen } from '../../components/pdfDialog/PdfDialogRahmen';
import { LohnKopfFelder } from './LohnKopfFelder';
import { jahrOptionenNachtrag, LOHN_PDF_SPALTE, monatOptionenNachtrag, type MonatJahr } from './lohnNachtragen';
import { PdfSpalte } from '../../components/pdfDialog/PdfSpalte';
import { LohnWerteFelder } from './LohnWerteFelder';
import { useLohnNachtragen } from './useLohnNachtragen';

interface Props {
    /** Fester Mitarbeiter; ohne Angabe wählt man aus den aktiven Mitarbeitern. */
    mitarbeiter?: { id: number; name: string };
    /** Vorbelegung von Monat und Jahr. */
    vorgabe: MonatJahr;
    /** Monat und Jahr fest (aus der Liste der fehlenden Abrechnungen geöffnet). */
    zeitraumFest?: boolean;
    /** Nur das vorgegebene Jahr, Monat frei. */
    jahrFest?: boolean;
    heute?: Date;
    onGespeichert: () => void;
    onSchliessen: () => void;
}

/**
 * „Lohnabrechnung nachtragen“: Bruttolohn eintragen, PDF freiwillig. Eine abgelegte PDF liest die KI
 * (Seiten und Bruttolohn des Mitarbeiters), die PDF steht zum Prüfen rechts daneben.
 * Genutzt am Mitarbeiter und in der Erfolgsanalyse.
 */
export function LohnabrechnungNachtragenDialog({ mitarbeiter, vorgabe, zeitraumFest, jahrFest, heute = new Date(), onGespeichert, onSchliessen }: Props) {
    const n = useLohnNachtragen({ mitarbeiter, vorgabe, zeitraumFest, jahrFest, heute, onGespeichert, onSchliessen });
    const { drueber } = useDateiAblage({ aktiv: true, gesperrt: n.sendet, onDatei: n.pdf.waehleDatei });

    return (
        <PdfDialogRahmen
            speichernText="Lohnabrechnung speichern"
            titel="Lohnabrechnung nachtragen"
            beschreibung="Bruttolohn von der Lohnabrechnung eintragen. Legen Sie die PDF rechts ab, schlägt die KI Seiten und Bruttolohn vor."
            sendet={n.sendet}
            sperrgrund={n.sperrgrund}
            onSpeichern={n.speichern}
            onSchliessen={onSchliessen}
            formular={id => (
                <>
                    <LohnKopfFelder
                        id={id}
                        mitarbeiterFest={mitarbeiter}
                        mitarbeiterId={n.auswahl.mitarbeiterId}
                        onMitarbeiter={n.waehleMitarbeiter}
                        monat={{ wert: n.auswahl.monat, optionen: monatOptionenNachtrag(Number(n.auswahl.jahr), heute), gesperrt: zeitraumFest, onWahl: n.waehleMonat }}
                        jahr={{ wert: n.auswahl.jahr, optionen: jahrOptionenNachtrag(heute), gesperrt: zeitraumFest || jahrFest, onWahl: n.waehleJahr }}
                        zeitraumVorgeschlagen={n.pdf.vorgeschlagen.includes('zeitraum')}
                    />
                    <LohnWerteFelder id={id} pdf={n.pdf} />
                </>
            )}
            pdfSpalte={
                <PdfSpalte
                    {...LOHN_PDF_SPALTE}
                    quelle={n.pdf.datei}
                    dateiname={n.pdf.datei?.name ?? null}
                    sprungSeite={n.pdf.sprungSeite}
                    drueber={drueber}
                    gesperrt={n.sendet}
                    dateiFehler={n.pdf.fehler.datei}
                    onDatei={n.pdf.waehleDatei}
                    mitAndererPdf
                    kopfAktionen={
                        <Button variant="ghost" size="sm" aria-label="PDF entfernen" title="PDF entfernen" disabled={n.sendet}
                            onClick={() => n.pdf.waehleDatei(null)}>
                            <X aria-hidden className="h-4 w-4" />
                        </Button>
                    }
                />
            }
        />
    );
}
