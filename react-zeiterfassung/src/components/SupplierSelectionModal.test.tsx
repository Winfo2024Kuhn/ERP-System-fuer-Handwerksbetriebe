import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, expect, it, vi } from 'vitest'
import { SupplierSelectionModal } from './SupplierSelectionModal'

afterEach(() => vi.unstubAllGlobals())

it('zeigt einen Ladefehler mit „Neu laden“ statt „keine Lieferanten“', async () => {
    const holen = vi.fn().mockResolvedValueOnce(new Response('', { status: 500 }))
        .mockResolvedValue(new Response(JSON.stringify([{ id: 3, firmenname: 'Stahlhandel Muster' }])))
    vi.stubGlobal('fetch', holen)
    const waehle = vi.fn()
    render(<SupplierSelectionModal isOpen onClose={() => {}} onSelect={waehle} />)
    expect(await screen.findByText('Lieferanten konnten nicht geladen werden.')).toBeInTheDocument()
    expect(screen.queryByText('Keine Lieferanten verfügbar')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Neu laden' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Stahlhandel Muster' }))
    expect(waehle).toHaveBeenCalledWith({ id: 3, firmenname: 'Stahlhandel Muster' })
})
