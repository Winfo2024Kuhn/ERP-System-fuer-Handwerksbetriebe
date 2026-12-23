import { ChevronDown, Download, Mail, Send } from 'lucide-react';
import { Button } from '../../ui/button';
import { DropdownMenu, DropdownMenuContent, DropdownMenuTrigger } from '../../ui/dropdown-menu';
import { MenueEintrag } from './MenueEintrag';

interface VersendenMenueProps {
    emailLoading: boolean;
    /** Warum gerade nichts verschickt werden kann; steht dann an den gesperrten Einträgen. */
    sperrgrund?: string | null;
    onSendEmail: () => void;
    onExport: () => void;
}

/** „Versenden“: die eine Hauptaktion der Leiste – per E-Mail oder als PDF. */
export function VersendenMenue({ emailLoading, sperrgrund, onSendEmail, onExport }: VersendenMenueProps) {
    return (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button size="sm" className="h-7 px-3 text-[11px] gap-1 bg-rose-600 hover:bg-rose-700 text-white shadow-sm">
                    {emailLoading
                        ? <span className="w-3 h-3 border-2 border-rose-200 border-t-white rounded-full motion-safe:animate-spin" aria-hidden="true" />
                        : <Send className="w-3 h-3" aria-hidden="true" />}
                    Versenden
                    <ChevronDown className="w-3 h-3" aria-hidden="true" />
                </Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-72">
                <MenueEintrag Icon={Mail} label="Per E-Mail senden" beschreibung={sperrgrund ?? 'Dokument als PDF an den Kunden mailen'}
                    onSelect={onSendEmail} disabled={emailLoading || !!sperrgrund} />
                <MenueEintrag Icon={Download} label="PDF herunterladen" beschreibung={sperrgrund ?? 'Fertiges Dokument als PDF speichern'}
                    onSelect={onExport} disabled={!!sperrgrund} />
            </DropdownMenuContent>
        </DropdownMenu>
    );
}
