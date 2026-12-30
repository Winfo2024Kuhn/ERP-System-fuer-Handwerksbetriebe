import { Archive, Loader2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { AblegenInfo } from './bestellungenInfos';
import type { SammelText } from './useBestellungsAktionen';

interface Props {
    art: 'angebote' | 'bestellungen';
    geladen: number;
    gesamt: number;
    laeuft: boolean;
    onAblegen: (text: SammelText) => void;
}

function sammelText(art: Props['art'], geladen: number, gesamt: number): SammelText {
    const einzahl = geladen === 1;
    const was = art === 'angebote'
        ? (einzahl ? '1 älteres Angebot' : `${geladen} ältere Angebote`)
        : (einzahl ? '1 Bestellung ohne Rechnung' : `${geladen} Bestellungen ohne Rechnung`);
    const rest = gesamt - geladen;
    const saetze = [
        `${was} ${einzahl ? 'steht' : 'stehen'} danach unter „Vergangene“.`,
        rest === 1 ? 'Die eine noch nicht geladene bleibt hier.' : rest > 1 ? `Die ${rest} noch nicht geladenen bleiben hier.` : '',
    ];
    return {
        titel: art === 'angebote' ? 'Ältere Angebote ablegen?' : 'Bestellungen ohne Rechnung ablegen?',
        frage: saetze.filter(Boolean).join(' '),
        erfolg: `${was} abgelegt.`,
    };
}

/** „Alle ablegen“ über einer Gruppe alter Karten, mit Erklärung daneben. */
export function SammelAblegen({ art, geladen, gesamt, laeuft, onAblegen }: Props) {
    const Icon = laeuft ? Loader2 : Archive;
    return (
        <div className="flex shrink-0 items-center gap-1">
            <Button size="sm" variant="outline" disabled={laeuft} onClick={() => onAblegen(sammelText(art, geladen, gesamt))}>
                <Icon className={laeuft ? 'h-4 w-4 motion-safe:animate-spin' : 'h-4 w-4'} aria-hidden="true" />
                {geladen >= gesamt ? 'Alle ablegen' : 'Angezeigte ablegen'}
            </Button>
            <AblegenInfo />
        </div>
    );
}
