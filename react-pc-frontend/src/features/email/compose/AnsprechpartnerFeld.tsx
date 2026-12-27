import { HintergrundInfo } from '../../../components/ui/info-button';
import { Label } from '../../../components/ui/label';
import { Select } from '../../../components/ui/select-custom';
import { cn } from '../../../lib/utils';
import type { AnsprechpartnerWahl } from './useAnsprechpartnerWahl';

const FELD_ID = 'email-ansprechpartner';
const HINWEIS_ID = `${FELD_ID}-hinweis`;

/** Zeile „Ansprechpartner“ unter dem An-Feld: wechselt Empfänger und Anrede. */
export function AnsprechpartnerFeld({ inline, wahl, gesperrt }: { inline: boolean; wahl: AnsprechpartnerWahl; gesperrt: boolean }) {
    return (
        <div className={cn(inline ? 'space-y-1 pl-[76px]' : 'space-y-2')}>
            <div className={cn(inline && 'flex items-center gap-3')}>
                <div className={cn('flex shrink-0 items-center gap-1', !inline && 'mb-2')}>
                    <Label htmlFor={FELD_ID} className="mb-0">Ansprechpartner</Label>
                    <HintergrundInfo
                        titel="Ansprechpartner"
                        hintergrund="Das Programm trägt die Adresse der Person ein und passt die Anrede im Text an."
                        wirkung="Das PDF im Anhang ändert sich dadurch nicht. Hast du die Anrede selbst umgeschrieben, bleibt dein Text stehen."
                    />
                </div>
                <Select
                    id={FELD_ID}
                    aria-label="Ansprechpartner"
                    aria-describedby={wahl.hinweis ? HINWEIS_ID : undefined}
                    value={wahl.wert}
                    options={wahl.optionen}
                    onChange={wert => wahl.waehle(Number(wert))}
                    placeholder="Ansprechpartner wählen"
                    disabled={gesperrt}
                    className="min-w-0 flex-1"
                />
            </div>
            {wahl.hinweis && <p id={HINWEIS_ID} role="status" className="text-sm text-slate-600">{wahl.hinweis}</p>}
        </div>
    );
}
