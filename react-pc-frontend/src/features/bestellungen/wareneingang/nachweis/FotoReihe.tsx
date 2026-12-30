import { ThumbnailImage } from '../../../../components/ui/ThumbnailImage';
import { toSafeResourceUrl } from '../../../../lib/htmlSanitizer';
import type { NachweisFoto } from '../wareneingangTypen';

/** Kleine Fotos nebeneinander, ein Klick vergrößert. `zu` sagt, was darauf ist. */
export function FotoReihe({ fotos, zu, onOeffnen }: { fotos: NachweisFoto[]; zu: string; onOeffnen: (foto: NachweisFoto) => void }) {
    return (
        <ul className="flex flex-wrap gap-2">
            {fotos.map((foto, index) => (
                <li key={foto.id}>
                    <button type="button" onClick={() => onOeffnen(foto)} aria-label={`Foto ${index + 1} zu ${zu} vergrößern`} title="Foto vergrößern"
                        className="block h-16 w-16 cursor-pointer overflow-hidden rounded-lg border border-slate-200 transition-colors hover:border-rose-300 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                        <ThumbnailImage src={toSafeResourceUrl(foto.vorschauUrl)} fallbackSrc={toSafeResourceUrl(foto.url)} alt="" className="object-cover" />
                    </button>
                </li>
            ))}
        </ul>
    );
}
