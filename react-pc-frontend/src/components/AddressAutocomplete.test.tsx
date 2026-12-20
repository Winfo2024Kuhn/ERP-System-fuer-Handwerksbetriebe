import { useState } from 'react';
import { render, screen, waitFor, act } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { AddressAutocomplete, type AddressValue } from './AddressAutocomplete';

const mockFetch = vi.fn();
global.fetch = mockFetch as unknown as typeof fetch;

const photonResponse = {
    features: [
        {
            properties: {
                street: 'Musterstraße',
                housenumber: '12',
                postcode: '30163',
                city: 'Hannover',
                country: 'Deutschland',
                countrycode: 'DE'
            }
        },
        {
            properties: {
                street: 'Musterstraße',
                housenumber: '12a',
                postcode: '30163',
                city: 'Hannover',
                country: 'Deutschland',
                countrycode: 'DE'
            }
        }
    ]
};

function jsonResponse(body: unknown): Response {
    return {
        ok: true,
        json: async () => body
    } as Response;
}

function hostnameOf(url: string): string {
    try {
        return new URL(url).hostname.toLowerCase();
    } catch {
        return '';
    }
}

function mockUrlRouter(routes: { photon: unknown; nominatim: unknown }) {
    mockFetch.mockImplementation((url: string) => {
        const host = hostnameOf(url);
        if (host === 'photon.komoot.io') return Promise.resolve(jsonResponse(routes.photon));
        if (host === 'nominatim.openstreetmap.org') return Promise.resolve(jsonResponse(routes.nominatim));
        return Promise.resolve(jsonResponse({}));
    });
}

function renderComponent(initial: Partial<AddressValue> = {}) {
    const value: AddressValue = { strasse: '', plz: '', ort: '', ...initial };
    const onChange = vi.fn();
    const utils = render(<AddressAutocomplete value={value} onChange={onChange} />);
    return { ...utils, onChange };
}

function Kontrolliert({ start = {} }: { start?: Partial<AddressValue> }) {
    const [value, setValue] = useState<AddressValue>({ strasse: '', plz: '', ort: '', ...start });
    return <AddressAutocomplete value={value} onChange={setValue} />;
}

async function tippe(text: string, start: Partial<AddressValue> = {}) {
    const user = userEvent.setup();
    render(<Kontrolliert start={start} />);
    const feld = screen.getByLabelText('Straße');
    await user.click(feld);
    await user.type(feld, text);
    return { user, feld };
}

describe('AddressAutocomplete', () => {
    beforeEach(() => {
        mockFetch.mockReset();
        mockUrlRouter({ photon: photonResponse, nominatim: [] });
    });

    afterEach(() => {
        vi.useRealTimers();
    });

    it('rendert drei Eingabefelder (Straße, PLZ, Ort)', () => {
        renderComponent();
        expect(screen.getByLabelText('Straße')).toBeInTheDocument();
        expect(screen.getByLabelText('PLZ')).toBeInTheDocument();
        expect(screen.getByLabelText('Ort')).toBeInTheDocument();
    });

    it('zeigt initiale Werte an', () => {
        renderComponent({ strasse: 'Hauptstr. 1', plz: '12345', ort: 'Berlin' });
        expect(screen.getByLabelText('Straße')).toHaveValue('Hauptstr. 1');
        expect(screen.getByLabelText('PLZ')).toHaveValue('12345');
        expect(screen.getByLabelText('Ort')).toHaveValue('Berlin');
    });

    it('ruft onChange beim Tippen in Straßenfeld auf', async () => {
        const user = userEvent.setup();
        const { onChange } = renderComponent();
        await user.type(screen.getByLabelText('Straße'), 'A');
        expect(onChange).toHaveBeenCalledWith({ strasse: 'A', plz: '', ort: '' });
    });

    it('triggert keinen Fetch unter minChars', async () => {
        vi.useFakeTimers({ shouldAdvanceTime: true });
        renderComponent({ strasse: 'Mu' });
        await act(async () => {
            await vi.advanceTimersByTimeAsync(500);
        });
        expect(mockFetch).not.toHaveBeenCalled();
    });

    it('fragt Photon UND Nominatim parallel an (Race-Strategie)', async () => {
        await tippe('Musterstraße 12');
        await waitFor(() => expect(mockFetch).toHaveBeenCalled());
        const calledUrls = mockFetch.mock.calls.map(c => c[0] as string);
        expect(calledUrls.some(u => hostnameOf(u) === 'photon.komoot.io')).toBe(true);
        expect(calledUrls.some(u => hostnameOf(u) === 'nominatim.openstreetmap.org')).toBe(true);
        expect(calledUrls.some(u => u.includes(encodeURIComponent('Musterstraße 12')))).toBe(true);
    });

    it('zeigt Vorschläge im Dropdown nach dem Tippen', async () => {
        await tippe('Musterstraße');
        await waitFor(() => expect(screen.getByText('Musterstraße 12')).toBeInTheDocument());
        expect(screen.getAllByText('30163 Hannover, Deutschland').length).toBeGreaterThan(0);
    });

    it('füllt alle drei Felder beim Auswählen eines Vorschlags und sucht danach nicht erneut', async () => {
        const { user } = await tippe('Musterstraße');
        await waitFor(() => expect(screen.getByText('Musterstraße 12')).toBeInTheDocument());
        const anfragenVorher = mockFetch.mock.calls.length;

        await user.click(screen.getByText('Musterstraße 12'));

        expect(screen.getByLabelText('Straße')).toHaveValue('Musterstraße 12');
        expect(screen.getByLabelText('PLZ')).toHaveValue('30163');
        expect(screen.getByLabelText('Ort')).toHaveValue('Hannover');
        await new Promise(r => setTimeout(r, 300));
        expect(mockFetch.mock.calls.length).toBe(anfragenVorher);
        expect(screen.queryByText('Vorschläge von OpenStreetMap')).not.toBeInTheDocument();
    });

    describe('gespeicherte Adresse (Bearbeiten)', () => {
        it('startet beim Öffnen keine Suche und zeigt keine Liste', async () => {
            vi.useFakeTimers({ shouldAdvanceTime: true });
            renderComponent({ strasse: 'Musterstraße 12', plz: '30163', ort: 'Hannover' });
            await act(async () => {
                await vi.advanceTimersByTimeAsync(500);
            });
            expect(mockFetch).not.toHaveBeenCalled();
            expect(screen.queryByText('Musterstraße 12')).not.toBeInTheDocument();
            expect(screen.queryByText('Suche Adressen ...')).not.toBeInTheDocument();
        });

        it('startet keine Suche, wenn die Adresse von außen nachgeladen wird', async () => {
            vi.useFakeTimers({ shouldAdvanceTime: true });
            const onChange = vi.fn();
            const { rerender } = render(
                <AddressAutocomplete value={{ strasse: '', plz: '', ort: '' }} onChange={onChange} />
            );
            rerender(
                <AddressAutocomplete value={{ strasse: 'Musterstraße 12', plz: '30163', ort: 'Hannover' }} onChange={onChange} />
            );
            await act(async () => {
                await vi.advanceTimersByTimeAsync(500);
            });
            expect(mockFetch).not.toHaveBeenCalled();
            expect(screen.queryByText('Vorschläge von OpenStreetMap')).not.toBeInTheDocument();
        });

        it('öffnet beim Hineinklicken (Fokus) nichts', async () => {
            const user = userEvent.setup();
            render(<Kontrolliert start={{ strasse: 'Musterstraße 12' }} />);
            await user.click(screen.getByLabelText('Straße'));
            await new Promise(r => setTimeout(r, 300));
            expect(mockFetch).not.toHaveBeenCalled();
            expect(screen.queryByText('Vorschläge von OpenStreetMap')).not.toBeInTheDocument();
        });

        it('sucht erst, wenn selbst in der Straße getippt wird', async () => {
            const user = userEvent.setup();
            render(<Kontrolliert start={{ strasse: 'Musterstraße 1' }} />);
            const feld = screen.getByLabelText('Straße');
            await user.click(feld);
            await user.type(feld, '2');
            await waitFor(() => expect(screen.getByText('Musterstraße 12a')).toBeInTheDocument());
        });

        it('zeigt nach einer Adresse von außen beim Fokus keine alten Vorschläge', async () => {
            const user = userEvent.setup();
            function MitLaden() {
                const [value, setValue] = useState<AddressValue>({ strasse: '', plz: '', ort: '' });
                return (
                    <>
                        <AddressAutocomplete value={value} onChange={setValue} />
                        <button type="button" onClick={() => setValue({ strasse: 'Am Musterweg 5', plz: '12345', ort: 'Musterstadt' })}>
                            Anderen Kunden laden
                        </button>
                    </>
                );
            }
            render(<MitLaden />);
            const feld = screen.getByLabelText('Straße');
            await user.click(feld);
            await user.type(feld, 'Musterstraße');
            await waitFor(() => expect(screen.getByText('Musterstraße 12')).toBeInTheDocument());

            await user.click(screen.getByRole('button', { name: 'Anderen Kunden laden' }));
            await user.click(feld);

            expect(feld).toHaveValue('Am Musterweg 5');
            expect(screen.queryByText('Musterstraße 12')).not.toBeInTheDocument();
            expect(screen.queryByText('Vorschläge von OpenStreetMap')).not.toBeInTheDocument();
        });

        it('zeigt nach dem Tippen die Vorschläge beim erneuten Fokus wieder', async () => {
            const { user, feld } = await tippe('Musterstraße');
            await waitFor(() => expect(screen.getByText('Musterstraße 12')).toBeInTheDocument());
            await user.keyboard('{Escape}');
            expect(screen.queryByText('Musterstraße 12')).not.toBeInTheDocument();
            await user.click(screen.getByLabelText('PLZ'));
            await user.click(feld);
            expect(screen.getByText('Musterstraße 12')).toBeInTheDocument();
        });
    });

    it('deaktiviert alle Felder bei disabled=true', () => {
        const onChange = vi.fn();
        render(
            <AddressAutocomplete
                value={{ strasse: '', plz: '', ort: '' }}
                onChange={onChange}
                disabled
            />
        );
        expect(screen.getByLabelText('Straße')).toBeDisabled();
        expect(screen.getByLabelText('PLZ')).toBeDisabled();
        expect(screen.getByLabelText('Ort')).toBeDisabled();
    });

    it('rendert ohne Labels wenn showLabels=false', () => {
        const onChange = vi.fn();
        render(
            <AddressAutocomplete
                value={{ strasse: '', plz: '', ort: '' }}
                onChange={onChange}
                showLabels={false}
            />
        );
        expect(screen.queryByText('Straße')).not.toBeInTheDocument();
        expect(screen.queryByText('PLZ')).not.toBeInTheDocument();
        expect(screen.queryByText('Ort')).not.toBeInTheDocument();
    });

    it('filtert Ergebnisse nach erlaubten Ländercodes (Photon)', async () => {
        mockUrlRouter({
            photon: {
                features: [
                    { properties: { street: 'Foreign Rd', city: 'Paris', countrycode: 'FR' } },
                    { properties: { street: 'Hauptstr.', housenumber: '5', postcode: '10115', city: 'Berlin', countrycode: 'DE' } }
                ]
            },
            nominatim: []
        });

        await tippe('Hauptstr');
        await waitFor(() => expect(screen.getByText('Hauptstr. 5')).toBeInTheDocument());
        expect(screen.queryByText('Foreign Rd')).not.toBeInTheDocument();
    });

    it('nutzt Nominatim-Treffer wenn Photon leer zurückkommt', async () => {
        mockUrlRouter({
            photon: { features: [] },
            nominatim: [
                {
                    address: {
                        road: 'Friedenstraße',
                        house_number: '17',
                        postcode: '97259',
                        village: 'Greußenheim',
                        country: 'Deutschland',
                        country_code: 'de'
                    }
                }
            ]
        });

        await tippe('Friedenstraße 17 Greußenheim');
        await waitFor(() => expect(screen.getByText('Friedenstraße 17')).toBeInTheDocument());
        expect(screen.getByText('97259 Greußenheim, Deutschland')).toBeInTheDocument();
    });
});
