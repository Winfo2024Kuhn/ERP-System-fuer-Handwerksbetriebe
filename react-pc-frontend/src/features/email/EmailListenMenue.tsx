import { ArrowDown, ArrowUp, Ellipsis, MailCheck, ShieldQuestion } from 'lucide-react';
import { Button } from '../../components/ui/button';
import {
    DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuRadioGroup, DropdownMenuRadioItem, DropdownMenuSeparator, DropdownMenuTrigger,
} from '../../components/ui/dropdown-menu';
import type { Sortierung } from './listenAnsicht';
import { VIELLEICHT_SPAM } from './spamVerdacht';

interface EmailListenMenueProps {
    /** Fehlt, wenn es nichts zu markieren gibt. */
    onAlleGelesen?: () => void;
    /** Fehlt außerhalb des Posteingangs und solange der Filter schon an ist. */
    onNurVerdacht?: () => void;
    sortierung: Sortierung;
    onSortierung: (sortierung: Sortierung) => void;
}

const SORTIERUNGEN = [
    { wert: 'desc', text: 'Neueste zuerst', Symbol: ArrowDown },
    { wert: 'asc', text: 'Älteste zuerst', Symbol: ArrowUp },
] as const;

/** Menü „Mehr“ über der Mail-Liste: was man seltener braucht. */
export function EmailListenMenue({ onAlleGelesen, onNurVerdacht, sortierung, onSortierung }: EmailListenMenueProps) {
    return (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button type="button" variant="ghost" aria-label="Mehr" title="Mehr"
                    className="h-7 w-7 shrink-0 p-0 text-slate-500 hover:text-rose-700 data-[state=open]:bg-rose-50 data-[state=open]:text-rose-700">
                    <Ellipsis aria-hidden="true" className="h-4 w-4" />
                </Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-64">
                {onAlleGelesen && <DropdownMenuItem onSelect={onAlleGelesen}><MailCheck aria-hidden="true" />Alle als gelesen markieren</DropdownMenuItem>}
                {onNurVerdacht && <DropdownMenuItem onSelect={onNurVerdacht}><ShieldQuestion aria-hidden="true" />Nur „{VIELLEICHT_SPAM}“ zeigen</DropdownMenuItem>}
                {(onAlleGelesen || onNurVerdacht) && <DropdownMenuSeparator />}
                <DropdownMenuRadioGroup aria-label="Reihenfolge" value={sortierung} onValueChange={wert => onSortierung(wert as Sortierung)}>
                    {SORTIERUNGEN.map(({ wert, text, Symbol }) => (
                        <DropdownMenuRadioItem key={wert} value={wert} className="gap-2"><Symbol aria-hidden="true" className="h-4 w-4" />{text}</DropdownMenuRadioItem>
                    ))}
                </DropdownMenuRadioGroup>
            </DropdownMenuContent>
        </DropdownMenu>
    );
}
