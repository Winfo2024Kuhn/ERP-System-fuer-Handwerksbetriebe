import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { MinijobGrenzeAnzeige } from './MinijobGrenzeAnzeige';

afterEach(() => vi.unstubAllGlobals());

it('führt ohne eingetragene Grenze direkt zum Thema „Minijob-Grenze“', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response('[]', { status: 200 })));
    render(<MemoryRouter><ToastProvider><MinijobGrenzeAnzeige ersatz={null} /></ToastProvider></MemoryRouter>);
    expect(await screen.findByRole('link', { name: 'Grenze eintragen' })).toHaveAttribute('href', '/firma?reiter=lohn-stammdaten&unterreiter=minijob');
});
