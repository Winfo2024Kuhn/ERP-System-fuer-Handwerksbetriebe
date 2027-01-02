import type { CategoryDto, NotificationSummary, RecentItemDto } from './meldungen';

/** Bausteine für Tests rund um die Glocke. Nur Dummy-Daten (DSGVO). */

/** Eintrag mit Art aus der Kennung (`TERMIN:1` → Typ `TERMIN`), standardmäßig eine Neuigkeit. */
export function eintrag(id: string, teil: Partial<RecentItemDto> = {}): RecentItemDto {
    return {
        id, type: id.split(':')[0], title: id, subtitle: '', timestamp: '2026-10-11T02:00:17', link: '',
        art: 'NEUIGKEIT', dringend: false, wegklicken: 'GELESEN', ...teil,
    };
}

export function aufgabe(id: string, teil: Partial<RecentItemDto> = {}): RecentItemDto {
    return eintrag(id, { art: 'ZU_TUN', wegklicken: 'SPAETER', ...teil });
}

export function kategorie(type: string, count: number, teil: Partial<CategoryDto> = {}): CategoryDto {
    return { type, label: type, count, zuTunCount: 0, icon: '', link: '', ...teil };
}

/** Antwort des Servers; die Zähler ergeben sich aus den Kategorien. */
export function stand(categories: CategoryDto[], recentItems: RecentItemDto[] = []): NotificationSummary {
    const totalCount = categories.reduce((summe, c) => summe + c.count, 0);
    const zuTunCount = categories.reduce((summe, c) => summe + c.zuTunCount, 0);
    return { totalCount, zuTunCount, neuigkeitenCount: totalCount - zuTunCount, categories, recentItems };
}
