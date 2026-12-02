import { FileBadge, type LucideIcon } from 'lucide-react';
import type { LieferantDokumentTyp } from '../../../types';

export interface DokumentTypConfig {
    label: string;
    color: string;
    bgColor: string;
    borderColor: string;
    /** Nur wo die Farbe allein nicht reicht (Werkstoffzeugnis ist neutral wie Sonstiges, aber mit Zeugnis-Symbol). */
    icon?: LucideIcon;
}

/** Farben und Beschriftung je Belegart im Lieferanten-Reiter „Dokumente“. */
export const DOK_TYP_CONFIG: Record<string, DokumentTypConfig> = {
    ANGEBOT: { label: 'Angebot', color: 'text-blue-700', bgColor: 'bg-blue-50', borderColor: 'border-blue-200' },
    AUFTRAGSBESTAETIGUNG: { label: 'AB', color: 'text-purple-700', bgColor: 'bg-purple-50', borderColor: 'border-purple-200' },
    LIEFERSCHEIN: { label: 'Lieferschein', color: 'text-amber-700', bgColor: 'bg-amber-50', borderColor: 'border-amber-200' },
    WERKSTOFFZEUGNIS: { label: 'Werkstoffzeugnis', color: 'text-slate-700', bgColor: 'bg-slate-100', borderColor: 'border-slate-300', icon: FileBadge },
    RECHNUNG: { label: 'Rechnung', color: 'text-rose-700', bgColor: 'bg-rose-50', borderColor: 'border-rose-200' },
    GUTSCHRIFT: { label: 'Gutschrift', color: 'text-green-700', bgColor: 'bg-green-50', borderColor: 'border-green-200' },
    SONSTIG: { label: 'Sonstiges', color: 'text-slate-700', bgColor: 'bg-slate-50', borderColor: 'border-slate-200' },
};

const DEFAULT_CONFIG: DokumentTypConfig = { label: 'Dokument', color: 'text-slate-700', bgColor: 'bg-slate-50', borderColor: 'border-slate-200' };

export const getConfig = (typ: string): DokumentTypConfig => DOK_TYP_CONFIG[typ] || DEFAULT_CONFIG;

export const TYP_REIHENFOLGE: LieferantDokumentTyp[] = ['ANGEBOT', 'AUFTRAGSBESTAETIGUNG', 'LIEFERSCHEIN', 'WERKSTOFFZEUGNIS', 'RECHNUNG', 'GUTSCHRIFT', 'SONSTIG'];
