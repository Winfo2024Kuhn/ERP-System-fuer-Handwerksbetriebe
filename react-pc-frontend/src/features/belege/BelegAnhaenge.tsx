import { useRef, useState, type ChangeEvent } from 'react';
import { FileText, ImagePlus, Loader2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import DocumentPreviewModal from '../../components/DocumentPreviewModal';
import { HintergrundInfo } from '../../components/ui/info-button';
import { ImageViewer } from '../../components/ui/image-viewer';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { formatDatumUhrzeit } from '../../lib/datum';
import type { BelegAnhang } from '../../types';
import { haengeAn } from '../kasse/kasseApi';
import { anhangUrl } from './belegeApi';

/** So viele Dateien nimmt der Server je Beleg an. */
const HOECHSTENS = 10;

interface Props {
    belegId: number;
    anhaenge: BelegAnhang[];
    /** Text am Knopf, z. B. „Foto der Quittung anhängen“. */
    knopf?: string;
    onAngehaengt: (anhang: BelegAnhang) => void;
}

/** Was eine angehängte Datei kann und was nicht. Steht neben jeder Stelle zum Anhängen. */
export const AnhaengeInfo = () => (
    <HintergrundInfo titel="Weitere Dateien"
        hintergrund="Die Datei hängt an dieser Buchung. Anhängen geht auch noch nach dem Monatsabschluss."
        wirkung="Löschen lässt sie sich nicht mehr. Im Paket für den Steuerberater ist sie nicht dabei, zum Beispiel eine unterschriebene Lohnquittung gibst du ihm selbst." />
);

/** Weitere Dateien an einer Buchung, z. B. die unterschriebene Lohnquittung. Löschen gibt es bewusst nicht. */
export function BelegAnhaenge({ belegId, anhaenge, knopf = 'Foto oder PDF anhängen', onAngehaengt }: Props) {
    const toast = useToast();
    const feld = useRef<HTMLInputElement>(null);
    const [laedt, setLaedt] = useState(false);
    const [offen, setOffen] = useState<BelegAnhang | null>(null);
    const voll = anhaenge.length >= HOECHSTENS;

    const beiDatei = (e: ChangeEvent<HTMLInputElement>) => {
        const datei = e.target.files?.[0];
        e.target.value = '';
        if (!datei) return;
        setLaedt(true);
        haengeAn(belegId, datei).then(
            (anhang) => { toast.success('Datei an die Buchung gehängt.'); onAngehaengt(anhang); },
            (err: unknown) => toast.error(fehlerText(err, 'Die Datei konnte nicht angehängt werden.')),
        ).finally(() => setLaedt(false));
    };

    return (
        <div className="space-y-2">
            {anhaenge.length > 0 && (
                <ul aria-label="Weitere Dateien" className="space-y-1.5">
                    {anhaenge.map((a) => (
                        <li key={a.id}>
                            <button type="button" onClick={() => setOffen(a)} className="flex min-h-11 w-full items-center gap-2 rounded-lg border border-slate-200 px-3 py-1.5 text-left text-sm transition-colors hover:border-rose-300 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                                <FileText className="h-4 w-4 shrink-0 text-slate-500" aria-hidden="true" />
                                <span className="min-w-0"><span className="block break-all font-medium text-slate-900">{a.dateiname}</span><span className="text-slate-600">{formatDatumUhrzeit(a.hochgeladenAm)}</span></span>
                            </button>
                        </li>
                    ))}
                </ul>
            )}
            <input ref={feld} type="file" accept="image/*,application/pdf" className="hidden" aria-label={knopf} onChange={beiDatei} />
            <Button type="button" variant="outline" className="min-h-11 lg:min-h-10" disabled={laedt || voll} onClick={() => feld.current?.click()}>
                {laedt ? <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" /> : <ImagePlus className="h-4 w-4" aria-hidden="true" />}{knopf}
            </Button>
            {voll && <p className="text-sm text-slate-600">Mehr als {HOECHSTENS} Dateien gehen nicht an eine Buchung.</p>}
            {offen && (offen.mimeType.startsWith('image/')
                ? <ImageViewer src={anhangUrl(belegId, offen.id)} alt={offen.dateiname} onClose={() => setOffen(null)} />
                : <DocumentPreviewModal doc={{ url: anhangUrl(belegId, offen.id), title: offen.dateiname }} onClose={() => setOffen(null)} />)}
        </div>
    );
}
