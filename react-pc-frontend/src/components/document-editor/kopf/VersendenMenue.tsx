import { ChevronDown, Download, Mail, Send } from 'lucide-react';
import { Button } from '../../ui/button';
import { DropdownMenu, DropdownMenuContent, DropdownMenuTrigger } from '../../ui/dropdown-menu';
import { MenueEintrag, PDF_ENTSTEHT } from './MenueEintrag';

interface VersendenMenueProps {
    /** Gerade entsteht ein PDF zum Herunterladen oder Mailen. */
    laeuft: boolean;
    /** Warum gerade nichts verschickt werden kann; steht dann an den gesperrten Einträgen. */
    sperrgrund?: string | null;
    onSendEmail: () => void;
    onExport: () => void;
}

/** „Versenden“: die eine Hauptaktion der Leiste – per E-Mail oder als PDF. */
export function VersendenMenue({ laeuft, sperrgrund, onSendEmail, onExport }: VersendenMenueProps) {
    const grund = laeuft ? PDF_ENTSTEHT : sperrgrund;
    return (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button size="sm" className="h-7 px-3 text-[11px] gap-1 bg-rose-600 hover:bg-rose-700 text-white shadow-sm">
                    {laeuft
                        ? <span className="w-3 h-3 border-2 border-rose-200 border-t-white rounded-full motion-safe:animate-spin" aria-hidden="true" />
                        : <Send className="w-3 h-3" aria-hidden="true" />}
                    <span aria-live="polite">{laeuft ? 'Wird vorbereitet…' : 'Versenden'}</span>
                    <ChevronDown className="w-3 h-3" aria-hidden="true" />
                </Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-72">
                <MenueEintrag Icon={Mail} label="Per E-Mail senden" beschreibung={grund ?? 'Dokument als PDF an den Kunden mailen'}
                    onSelect={onSendEmail} disabled={!!grund} />
                <MenueEintrag Icon={Download} label="PDF herunterladen" beschreibung={grund ?? 'Fertiges Dokument als PDF speichern'}
                    onSelect={onExport} disabled={!!grund} />
            </DropdownMenuContent>
        </DropdownMenu>
    );
}
