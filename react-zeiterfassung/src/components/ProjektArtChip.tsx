import { cn } from '../lib/utils'
import { projektArtKlassen, projektArtText } from './projektArt'

interface Props {
    art?: string | null
    /** Anzeigename vom Server (z. B. `projektArtDisplayName`), hat Vorrang. */
    anzeigeName?: string | null
    /** `eckig` in der Projektliste, `rund` in der Projektauswahl der Zeiterfassung. */
    form?: 'eckig' | 'rund'
}

const FORM = {
    eckig: 'text-[10px] px-1.5 py-0.5 rounded',
    rund: 'inline-flex items-center px-2 py-0.5 rounded-full text-xs',
}

/** Kennzeichen der Projektart (Pauschal, Regie, Intern, Garantie) in Listen der Handy-App. */
export function ProjektArtChip({ art, anzeigeName, form = 'eckig' }: Props) {
    if (!art) return null
    return (
        <span className={cn('font-medium flex-shrink-0', FORM[form], projektArtKlassen(art))}>
            {projektArtText(art, anzeigeName)}
        </span>
    )
}
