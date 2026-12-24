import { Loader2, Share2 } from 'lucide-react';
import { Aufklappbar } from '../../../ui/aufklappbar';
import { Button } from '../../../ui/button';

interface WindowsFreigabeAnleitungProps {
    freigebend: boolean;
    pfadFehlt: boolean;
    onFreigeben: () => void;
}

/** Aufklappbare Anleitung, wie man den Ordner unter Windows selbst freigibt. */
export function WindowsFreigabeAnleitung({ freigebend, pfadFehlt, onFreigeben }: WindowsFreigabeAnleitungProps) {
    return (
        <Aufklappbar titel="So gibst du den Ordner im Netzwerk frei">
            <div className="max-w-[85ch] space-y-2 rounded-lg bg-slate-50 p-4 text-sm text-slate-700">
                <p>1. Im Windows-Explorer mit der rechten Maustaste auf den Ordner klicken → <strong>Eigenschaften</strong>.</p>
                <p>2. Reiter <strong>Freigabe</strong> → <strong>Freigeben...</strong> → Kollegen oder „Jeder“ hinzufügen → <strong>Freigeben</strong>.</p>
                <p>3. Die angezeigte Adresse (z. B. \\BUERO-PC\Zeichnungen) oben als Netzwerk-Adresse eintragen.</p>
                <div className="pt-2">
                    <Button variant="outline" onClick={onFreigeben} disabled={freigebend || pfadFehlt}>
                        {freigebend ? <Loader2 className="w-4 h-4 motion-safe:animate-spin" /> : <Share2 className="w-4 h-4" />}
                        {freigebend ? 'Gebe frei...' : 'Oder: Ordner automatisch freigeben'}
                    </Button>
                    <p className="text-xs text-slate-500 mt-1">
                        Windows fragt dabei einmal nach Administrator-Rechten. Der Ordner muss vorher gespeichert sein.
                    </p>
                </div>
            </div>
        </Aufklappbar>
    );
}
