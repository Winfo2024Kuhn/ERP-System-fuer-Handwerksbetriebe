import { FileEdit, MoreHorizontal, Printer, Upload } from 'lucide-react';
import { Button } from '../../ui/button';
import { DropdownMenu, DropdownMenuContent, DropdownMenuTrigger } from '../../ui/dropdown-menu';
import { MenueEintrag, PDF_ENTSTEHT } from './MenueEintrag';

interface WeitereAktionenMenueProps {
    /** GAEB-Import nur im bearbeitbaren Dokument. */
    onGaebImport?: () => void;
    /** Drucken und Entwurf fehlen in der Ansicht eines eingefrorenen Stands. */
    onPrint?: () => void;
    onSendDraft?: () => void;
    /** Gerade entsteht ein PDF zum Herunterladen oder Mailen. */
    laeuft: boolean;
    /** Warum gerade kein PDF entstehen kann; steht dann an den gesperrten Einträgen. */
    sperrgrund?: string | null;
}

/** „⋯“: seltene Aktionen, damit die Leiste ruhig bleibt. Ohne Einträge kein Knopf. */
export function WeitereAktionenMenue({ onGaebImport, onPrint, onSendDraft, laeuft, sperrgrund }: WeitereAktionenMenueProps) {
    const grund = laeuft ? PDF_ENTSTEHT : sperrgrund;
    if (!onGaebImport && !onPrint && !onSendDraft) return null;
    return (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button
                    variant="ghost"
                    size="sm"
                    aria-label="Weitere Aktionen"
                    title="Weitere Aktionen"
                    className="h-7 w-7 p-0 rounded-md text-slate-500 hover:text-slate-900"
                >
                    <MoreHorizontal className="w-4 h-4" aria-hidden="true" />
                </Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-80">
                {onGaebImport && (
                    <MenueEintrag Icon={Upload} label="GAEB importieren"
                        beschreibung={laeuft ? PDF_ENTSTEHT : 'Leistungsverzeichnis aus einer GAEB-Datei (.x83, .xml) übernehmen'}
                        onSelect={onGaebImport} disabled={laeuft} />
                )}
                {onPrint && <MenueEintrag Icon={Printer} label="Drucken" beschreibung={grund ?? 'Dokument ausdrucken'} onSelect={onPrint} disabled={!!grund} />}
                {onSendDraft && (
                    <MenueEintrag Icon={FileEdit} label="Entwurf senden"
                        beschreibung={grund ?? 'Entwurf mit Wasserzeichen senden. Das Dokument bleibt offen und änderbar.'}
                        onSelect={onSendDraft} disabled={!!grund} />
                )}
            </DropdownMenuContent>
        </DropdownMenu>
    );
}
