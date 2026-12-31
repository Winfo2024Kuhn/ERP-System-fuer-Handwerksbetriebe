import type { LucideIcon } from 'lucide-react';
import { BookOpen, FileDown, HandCoins, Landmark, MoreHorizontal, PiggyBank, Settings, Wallet } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuSeparator, DropdownMenuTrigger } from '../../components/ui/dropdown-menu';
import { BEWEGUNGEN, type BewegungsArt } from './buchen/bewegungen';

const SYMBOL: Record<BewegungsArt, LucideIcon> = { VON_BANK_GEHOLT: Landmark, ZUR_BANK_GEBRACHT: PiggyBank, EIGENES_GELD_EINGELEGT: Wallet, GELD_PRIVAT_ENTNOMMEN: HandCoins };

export type WeitereWahl = BewegungsArt | 'EXPORT' | 'EINSTELLUNGEN' | 'ANLEITUNG';

const SELTEN: [WeitereWahl, string, LucideIcon][] = [
    ['EXPORT', 'Monats-Export (PDF)', FileDown], ['EINSTELLUNGEN', 'Kassen-Einstellungen', Settings], ['ANLEITUNG', 'So funktioniert die Kasse', BookOpen],
];

/** Seltenes der Kasse, einen Klick tiefer. */
export function WeitereMenue({ onWaehle }: { onWaehle: (wahl: WeitereWahl) => void }) {
    const eintrag = (wahl: WeitereWahl, text: string, Symbol: LucideIcon) => (
        <DropdownMenuItem key={wahl} className="max-sm:min-h-11" onSelect={() => onWaehle(wahl)}><Symbol className="h-4 w-4" aria-hidden="true" />{text}</DropdownMenuItem>
    );
    return (
        <DropdownMenu>
            <DropdownMenuTrigger asChild><Button type="button" variant="outline" className="max-sm:min-h-11 max-sm:flex-1"><MoreHorizontal className="h-4 w-4" aria-hidden="true" />Weitere</Button></DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-64">
                {(Object.keys(BEWEGUNGEN) as BewegungsArt[]).map((art) => eintrag(art, BEWEGUNGEN[art].titel, SYMBOL[art]))}
                <DropdownMenuSeparator />
                {SELTEN.map(([wahl, text, symbol]) => eintrag(wahl, text, symbol))}
            </DropdownMenuContent>
        </DropdownMenu>
    );
}
