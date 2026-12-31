import { render, waitFor } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { expect, it } from 'vitest';
import { BelegeKasseWeiterleitung } from './BelegeKasseWeiterleitung';

it.each([
    ['/belege-kasse', '/belege'],
    ['/belege-kasse?belegId=9&quelle=paket', '/belege?belegId=9'],
    ['/belege-kasse?belegId=9%2F..', '/belege'],
])('leitet %s nach %s, ohne einen Schritt für „Zurück“ zu lassen', async (alt, neu) => {
    const router = createMemoryRouter([{ path: '/belege-kasse', element: <BelegeKasseWeiterleitung /> }, { path: '*', element: null }], { initialEntries: ['/projekte', alt] });
    render(<RouterProvider router={router} />);
    await waitFor(() => expect(router.state.location.pathname + router.state.location.search).toBe(neu));
    await router.navigate(-1);
    expect(router.state.location.pathname).toBe('/projekte');
});
