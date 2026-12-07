import { useRef, type ReactNode, type Ref } from 'react';
import { FileUp, Upload } from 'lucide-react';
import { cn } from '../lib/utils';
import { Button } from './ui/button';

/**
 * Unsichtbare Dateiauswahl für PDFs. Geöffnet wird sie über einen sichtbaren Knopf (`ref.current.click()`),
 * damit sie per Tastatur erreichbar bleibt; nach der Wahl wird sie geleert, damit dieselbe Datei erneut geht.
 */
export function PdfDateiEingabe({ ref, beschriftung, onDatei }: { ref: Ref<HTMLInputElement>; beschriftung: string; onDatei: (datei: File) => void }) {
    return (
        <input ref={ref} type="file" accept="application/pdf,.pdf" className="sr-only" tabIndex={-1} aria-label={beschriftung}
            onChange={e => {
                const datei = e.target.files?.[0];
                e.target.value = '';
                if (datei) onDatei(datei);
            }} />
    );
}

interface Props {
    /** Name der unsichtbaren Dateiauswahl (für Screenreader und Tests). */
    beschriftung: string;
    /** Kurzer Satz unter „PDF hierher ziehen“, z. B. erlaubte Größe. */
    hinweis: string;
    /** Gerade wird eine Datei darübergezogen (`useDateiAblage`). */
    drueber: boolean;
    gesperrt?: boolean;
    fehler?: string | null;
    onDatei: (datei: File) => void;
    /** Weitere Knöpfe unter „PDF auswählen“, z. B. „Bisherige PDF behalten“. */
    children?: ReactNode;
    className?: string;
}

/**
 * Ablagefläche für eine PDF: gestrichelter Rahmen, beim Darüberziehen Rose, dazu „PDF auswählen“ für
 * Maus und Tastatur. Das Ablegen selbst fängt der Aufrufer (z. B. `useDateiAblage` für den ganzen Dialog).
 */
export function PdfAblageFeld({ beschriftung, hinweis, drueber, gesperrt, fehler, onDatei, children, className }: Props) {
    const eingabe = useRef<HTMLInputElement>(null);
    return (
        <div className={cn(
            'flex h-full min-h-[16rem] flex-col items-center justify-center gap-3 rounded-lg border-2 border-dashed p-6 text-center motion-safe:transition-colors',
            drueber ? 'border-rose-400 bg-rose-50' : 'border-slate-300 bg-slate-50',
            className,
        )}>
            <FileUp aria-hidden className={cn('h-10 w-10', drueber ? 'text-rose-600' : 'text-slate-400')} />
            <div>
                <p className="text-sm font-semibold text-slate-800">{drueber ? 'PDF jetzt loslassen' : 'PDF hierher ziehen'}</p>
                <p className="mt-1 text-xs text-slate-600">{hinweis}</p>
            </div>
            <PdfDateiEingabe ref={eingabe} beschriftung={beschriftung} onDatei={onDatei} />
            <div className="flex flex-wrap justify-center gap-2">
                <Button variant="outline" size="sm" disabled={gesperrt} onClick={() => eingabe.current?.click()}>
                    <Upload aria-hidden className="h-4 w-4" />
                    PDF auswählen
                </Button>
                {children}
            </div>
            {fehler && <p role="alert" className="text-sm text-rose-700">{fehler}</p>}
        </div>
    );
}
