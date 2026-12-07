import { OfflineService } from '../../services/OfflineService'
import type { Kunde } from './kunde'

/** Ohne Suchbegriff die Kunden aus dem Zwischenspeicher (auch ohne Netz), sonst die Treffer vom Server. */
export async function ladeKunden(suche: string): Promise<Kunde[]> {
    return (suche ? await OfflineService.searchKunden(suche) : await OfflineService.getKunden()) as Kunde[]
}
