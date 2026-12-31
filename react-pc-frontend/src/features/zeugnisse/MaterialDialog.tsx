import { useState } from 'react';
import { AlertCircle } from 'lucide-react';
import { PdfDialogRahmen } from '../../components/pdfDialog/PdfDialogRahmen';
import { DecimalInput } from '../../components/ui/decimal-input';
import { DialogEbene } from '../../components/ui/dialog';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { PdfCanvasViewer } from '../../components/ui/PdfCanvasViewer';
import { useToast } from '../../components/ui/toast';
import { useVerwerfenFrage } from '../../hooks/useVerwerfenFrage';
import { fehlerText } from '../../lib/apiFehler';
import { materialAnfrage, materialEntwurf, materialSperrgrund, type MaterialEntwurf } from './materialEntwurf';
import { speichereMaterial, type MaterialZiel } from './zeugnisApi';

/** „Dokument bearbeiten“ liegt mit z-50 fest über der Seite, dieser Dialog muss darüber liegen. */
const UEBER_DOKUMENT_Z_INDEX = 50;

/** Grenzen wie beim Server. */
const TEXTFELDER: { feld: keyof MaterialEntwurf; label: string; beispiel: string; max: number }[] = [
    { feld: 'werkstoff', label: 'Werkstoff', beispiel: 'z. B. S235JR', max: 100 },
    { feld: 'abmessung', label: 'Abmessung', beispiel: 'z. B. 50x5', max: 100 },
    { feld: 'charge', label: 'Charge', beispiel: 'z. B. 123456', max: 100 },
    { feld: 'artikelnummer', label: 'Artikelnummer', beispiel: 'z. B. FL-505', max: 64 },
];

interface Props {
    ziel: MaterialZiel;
    onGespeichert: () => void;
    onSchliessen: () => void;
}

/** Material eines Zeugnisses von Hand eintragen oder ändern, das Zeugnis steht zum Abschreiben daneben. */
export function MaterialDialog({ ziel, onGespeichert, onSchliessen }: Props) {
    const toast = useToast();
    const frage = useVerwerfenFrage();
    const [anfang] = useState(() => materialEntwurf(ziel.zeile));
    const [entwurf, setEntwurf] = useState(anfang);
    const [sendet, setSendet] = useState(false);
    const [fehler, setFehler] = useState<string | null>(null);
    const grund = materialSperrgrund(entwurf);
    const aendere = (feld: keyof MaterialEntwurf) => (wert: string) => setEntwurf(alt => ({ ...alt, [feld]: wert }));

    const schliesse = async () => {
        if (JSON.stringify(entwurf) === JSON.stringify(anfang) || await frage()) onSchliessen();
    };
    const speichere = async () => {
        setSendet(true);
        setFehler(null);
        try {
            const anfrage = materialAnfrage(entwurf);
            await speichereMaterial(ziel, anfrage);
            toast.success(`Material „${anfrage.bezeichnung}“ gespeichert.`);
            onGespeichert();
        } catch (err) {
            setFehler(fehlerText(err, 'Das Material konnte nicht gespeichert werden.'));
            setSendet(false);
        }
    };

    return (
        <DialogEbene ueberZIndex={UEBER_DOKUMENT_Z_INDEX}>
            <PdfDialogRahmen
                titel={ziel.zeile ? 'Material bearbeiten' : 'Material hinzufügen'}
                beschreibung="Trag ein, was im Zeugnis steht. Danach sucht das Programm die passende Position."
                sendet={sendet} sperrgrund={grund} speichernText="Speichern" onSpeichern={() => void speichere()} onSchliessen={() => void schliesse()}
                formular={id => (
                    <>
                        {fehler && (
                            <p role="alert" className="flex gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-800">
                                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                                {fehler}
                            </p>
                        )}
                        <div>
                            <Label htmlFor={`${id}-bezeichnung`}>Bezeichnung</Label>
                            <Input id={`${id}-bezeichnung`} value={entwurf.bezeichnung} onChange={e => aendere('bezeichnung')(e.target.value)} placeholder="z. B. Flachstahl" maxLength={500} required autoFocus />
                        </div>
                        {TEXTFELDER.map(({ feld, label, beispiel, max }) => (
                            <div key={feld}>
                                <Label htmlFor={`${id}-${feld}`}>{label}</Label>
                                <Input id={`${id}-${feld}`} value={entwurf[feld]} onChange={e => aendere(feld)(e.target.value)} placeholder={beispiel} maxLength={max} />
                            </div>
                        ))}
                        <div className="grid grid-cols-2 gap-3">
                            <div>
                                <Label htmlFor={`${id}-menge`}>Menge</Label>
                                <DecimalInput id={`${id}-menge`} value={entwurf.menge} onChange={aendere('menge')} placeholder="z. B. 12,5" className="text-right tabular-nums" />
                            </div>
                            <div>
                                <Label htmlFor={`${id}-einheit`}>Einheit</Label>
                                <Input id={`${id}-einheit`} value={entwurf.einheit} onChange={e => aendere('einheit')(e.target.value)} placeholder="z. B. m" maxLength={20} />
                            </div>
                        </div>
                        {/* Feste Höhe, damit nichts springt */}
                        <p className="min-h-5 text-sm text-slate-600">{grund}</p>
                    </>
                )}
                pdfSpalte={(
                    <div className="h-full min-h-[24rem] overflow-hidden rounded-lg border border-slate-200 bg-slate-800">
                        <PdfCanvasViewer url={ziel.teil.pdfUrl} className="h-full" />
                    </div>
                )}
            />
        </DialogEbene>
    );
}
