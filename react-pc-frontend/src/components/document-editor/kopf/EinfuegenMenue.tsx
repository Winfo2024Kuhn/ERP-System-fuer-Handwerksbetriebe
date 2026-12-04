import { ChevronDown, Clock, FileText, FolderOpen, Minus, Package, Plus, ShoppingCart, Wrench } from 'lucide-react';
import { Button } from '../../ui/button';
import { DropdownMenu, DropdownMenuContent, DropdownMenuSeparator, DropdownMenuTrigger } from '../../ui/dropdown-menu';
import { cn } from '../../../lib/utils';
import { shopUnterzeile } from '../shopUnterzeile';
import { KOPF_KNOPF, MenueEintrag } from './MenueEintrag';

export interface EinfuegenMenueProps {
    isLocked: boolean;
    onOpenLeistungPicker: () => void;
    onOpenTextbausteinPicker: () => void;
    onOpenStundensatzPicker: () => void;
    onOpenMaterialPicker: () => void;
    /** Mit dieser Prop gibt es Material zusätzlich aus dem Lieferanten-Shop (IDS). */
    onOpenShopWarenkorb?: () => void;
    shopLieferantenNamen?: string[];
    onAddSectionHeader: () => void;
    onAddSeparator: () => void;
}

/** „+ Einfügen“: alle Bausteine des Dokuments in einem Menü statt sieben Knöpfen. */
export function EinfuegenMenue({
    isLocked, onOpenLeistungPicker, onOpenTextbausteinPicker, onOpenStundensatzPicker, onOpenMaterialPicker,
    onOpenShopWarenkorb, shopLieferantenNamen, onAddSectionHeader, onAddSeparator,
}: EinfuegenMenueProps) {
    return (
        <DropdownMenu>
            <DropdownMenuTrigger asChild disabled={isLocked}>
                <Button
                    variant="outline"
                    size="sm"
                    title={isLocked ? 'Das Dokument ist gesperrt – Einfügen ist nicht möglich' : undefined}
                    className={cn(KOPF_KNOPF, 'border-slate-200')}
                >
                    <Plus className="w-3.5 h-3.5" aria-hidden="true" />
                    Einfügen
                    <ChevronDown className="w-3 h-3 text-slate-400" aria-hidden="true" />
                </Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="start" className={onOpenShopWarenkorb ? 'w-80' : 'w-52'}>
                <MenueEintrag Icon={Wrench} label="Leistung" onSelect={onOpenLeistungPicker} />
                <MenueEintrag Icon={FileText} label="Textbaustein" onSelect={onOpenTextbausteinPicker} />
                <MenueEintrag Icon={Clock} label="Stundensatz" onSelect={onOpenStundensatzPicker} />
                {onOpenShopWarenkorb ? (<>
                    <MenueEintrag Icon={Package} label="Material aus Artikelstamm"
                        beschreibung="Artikel, die schon im Programm gepflegt sind" onSelect={onOpenMaterialPicker} />
                    <MenueEintrag Icon={ShoppingCart} label="Material aus Lieferanten-Shop"
                        beschreibung={shopUnterzeile(shopLieferantenNamen)} onSelect={onOpenShopWarenkorb} />
                </>) : (
                    <MenueEintrag Icon={Package} label="Material" onSelect={onOpenMaterialPicker} />
                )}
                <DropdownMenuSeparator />
                <MenueEintrag Icon={FolderOpen} label="Bauabschnitt" onSelect={onAddSectionHeader} />
                <MenueEintrag Icon={Minus} label="Trennlinie" onSelect={onAddSeparator} />
            </DropdownMenuContent>
        </DropdownMenu>
    );
}
