import { File, FileBadge, FileCheck, FileText, Receipt, Truck, type LucideIcon } from 'lucide-react';
import type { KettenDokumentTyp } from './bestellungenListe';

/** Ein Symbol je Dokumentart, überall gleich (Kette, Karte). */
export const BELEG_ICONS: Record<KettenDokumentTyp, LucideIcon> = {
    ANGEBOT: FileText,
    AUFTRAGSBESTAETIGUNG: FileCheck,
    LIEFERSCHEIN: Truck,
    WERKSTOFFZEUGNIS: FileBadge,
    RECHNUNG: Receipt,
    GUTSCHRIFT: Receipt,
    SONSTIG: File,
};
