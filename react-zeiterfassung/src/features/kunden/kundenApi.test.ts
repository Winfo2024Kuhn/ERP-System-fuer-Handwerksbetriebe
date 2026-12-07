import { afterEach, describe, expect, it, vi } from 'vitest'
import { OfflineService } from '../../services/OfflineService'
import { ladeKunden } from './kundenApi'

vi.mock('../../services/OfflineService', () => ({
    OfflineService: { getKunden: vi.fn(), searchKunden: vi.fn() },
}))

afterEach(() => vi.clearAllMocks())

describe('ladeKunden', () => {
    it('ohne Suche die Kunden aus dem Zwischenspeicher', async () => {
        vi.mocked(OfflineService.getKunden).mockResolvedValue([{ id: 1, name: 'Max Mustermann' }])
        expect(await ladeKunden('')).toEqual([{ id: 1, name: 'Max Mustermann' }])
        expect(OfflineService.searchKunden).not.toHaveBeenCalled()
    })

    it('mit Suche die Treffer vom Server', async () => {
        vi.mocked(OfflineService.searchKunden).mockResolvedValue([{ id: 2, name: 'Erika Musterfrau' }])
        expect(await ladeKunden('Erika')).toEqual([{ id: 2, name: 'Erika Musterfrau' }])
        expect(OfflineService.searchKunden).toHaveBeenCalledWith('Erika')
    })
})
