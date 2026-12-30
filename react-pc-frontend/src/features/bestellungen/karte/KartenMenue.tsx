import { useRef } from 'react';
import { Archive, FilePlus2, Files, FileSearch, MoreHorizontal, Unlink, Upload } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import {
    DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuPortal, DropdownMenuSeparator,
    DropdownMenuSub, DropdownMenuSubContent, DropdownMenuSubTrigger, DropdownMenuTrigger,
} from '../../../components/ui/dropdown-menu';
import type { KetteDokument } from '../ketteTypen';
import { belegTitel } from '../kettenLinieLogik';

interface Props {
    lieferant: string;
    gesperrt: boolean;
    onSuchen?: () => void;
    onHochladen?: () => void;
    onHinzufuegen?: () => void;
    /** Nur mit einer Auftragsbestätigung in der Bestellung. */
    onNeueVersion?: () => void;
    /** Belege, die wirklich verknüpft sind; nur die lassen sich abhängen. */
    abhaengbar: KetteDokument[];
    onAbhaengen: (dokument: KetteDokument) => void;
    onAblegen?: () => void;
}

/** „⋯“ in der Fußzeile: alles, was man selten braucht. Ohne Einträge kein Knopf. */
export function KartenMenue({ lieferant, gesperrt, onSuchen, onHochladen, onHinzufuegen, onNeueVersion, abhaengbar, onAbhaengen, onAblegen }: Props) {
    const danach = useRef<(() => void) | null>(null);
    /** Merkt die Aktion und führt sie erst aus, wenn das Menü zu ist: Sonst streiten Menü und Dialog um den Fokus. */
    const merke = (aktion: () => void) => { danach.current = aktion; };
    const beimSchliessen = () => {
        const aktion = danach.current;
        danach.current = null;
        aktion?.();
    };
    if (!onSuchen && !onHochladen && !onHinzufuegen && !onNeueVersion && abhaengbar.length === 0 && !onAblegen) return null;
    return (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button variant="ghost" size="sm" disabled={gesperrt} data-karten-menue=""
                    aria-label={`Weitere Aktionen für ${lieferant}`} title="Weitere Aktionen" className="h-9 w-9 shrink-0 p-0 text-slate-600 hover:text-rose-700">
                    <MoreHorizontal className="h-4 w-4" aria-hidden="true" />
                </Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-60" onCloseAutoFocus={beimSchliessen}>
                {onSuchen && <DropdownMenuItem onSelect={() => merke(onSuchen)}><FileSearch aria-hidden="true" />Rechnung suchen</DropdownMenuItem>}
                {onHochladen && <DropdownMenuItem onSelect={() => merke(onHochladen)}><Upload aria-hidden="true" />Rechnung hochladen</DropdownMenuItem>}
                {onHinzufuegen && <DropdownMenuItem onSelect={() => merke(onHinzufuegen)}><FilePlus2 aria-hidden="true" />Dokument hinzufügen</DropdownMenuItem>}
                {onNeueVersion && <DropdownMenuItem onSelect={() => merke(onNeueVersion)}><Files aria-hidden="true" />Neue Version festlegen</DropdownMenuItem>}
                {abhaengbar.length > 0 && (
                    <DropdownMenuSub>
                        <DropdownMenuSubTrigger><Unlink aria-hidden="true" />Beleg abhängen</DropdownMenuSubTrigger>
                        <DropdownMenuPortal>
                            <DropdownMenuSubContent className="max-w-80" collisionPadding={8}>
                                {abhaengbar.map(dok => (
                                    <DropdownMenuItem key={dok.id} onSelect={() => merke(() => onAbhaengen(dok))}>
                                        <span className="min-w-0 break-words">{belegTitel(dok)} abhängen</span>
                                    </DropdownMenuItem>
                                ))}
                            </DropdownMenuSubContent>
                        </DropdownMenuPortal>
                    </DropdownMenuSub>
                )}
                {onAblegen && (
                    <>
                        {(onSuchen || onHochladen || onHinzufuegen || onNeueVersion || abhaengbar.length > 0) && <DropdownMenuSeparator />}
                        <DropdownMenuItem onSelect={() => merke(onAblegen)}><Archive aria-hidden="true" />Ablegen</DropdownMenuItem>
                    </>
                )}
            </DropdownMenuContent>
        </DropdownMenu>
    );
}
