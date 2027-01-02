import { useDateiAdresse } from '../../hooks/useDateiAdresse';
import { dateiArt } from './dateiRegel';
import { DateiVorschau } from './DateiVorschau';

/** Vorschau einer gerade gewählten Datei (PDF oder Foto), bevor sie gespeichert ist. */
export function LokaleDatei({ datei }: { datei: File }) {
    const art = dateiArt(datei);
    const url = useDateiAdresse(datei, art);
    if (!url) return <div aria-hidden="true" className="min-h-0 w-full flex-1 rounded-lg bg-slate-200 motion-safe:animate-pulse" />;
    return <DateiVorschau key={url} url={url} mimeType={art} dateiname={datei.name} className="min-h-0 w-full flex-1" />;
}
