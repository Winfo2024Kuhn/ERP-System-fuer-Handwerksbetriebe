/** Dateien in „Planungsdokumente“: Frage nach früheren Ständen beim Hochladen. DSGVO: nur Dummy-Daten. */
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import DocumentManager from './DocumentManager';
import { ConfirmProvider } from './ui/confirm-dialog';
import { ToastProvider } from './ui/toast';

const MB = 1024 * 1024;
function datei(name: string, groesse = 10) {
    const f = new File(['x'], name);
    Object.defineProperty(f, 'size', { value: groesse });
    return f;
}

function stubbeFetch({ staendeAktiv = true }: { staendeAktiv?: boolean } = {}) {
    const gespeichert: object[] = [];
    const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
        if (url.startsWith('/api/werkstoffzeugnisse/')) return new Response(null, { status: 403 });
        if (init?.method === 'POST') {
            const mit = String(url).includes('staende=true');
            const neu = ((init.body as FormData).getAll('datei') as File[]).map((f, i) => {
                const passend = f.name.endsWith('.xlsx') || f.name.endsWith('.sza');
                return {
                    id: 40 + i, originalDateiname: f.name, gespeicherterDateiname: `abc-${i}.xlsx`, url: `/api/dokumente/abc-${i}.xlsx`, dokumentGruppe: 'PLANUNGSDOKUMENTE',
                    staendeMoeglich: passend, staendeAktiv: mit && passend && staendeAktiv,
                };
            });
            gespeichert.push(...neu);
            return new Response(JSON.stringify(neu));
        }
        return new Response(JSON.stringify(gespeichert));
    });
    vi.stubGlobal('fetch', fetchMock);
    return { uploads: () => fetchMock.mock.calls.filter(([, i]) => i?.method === 'POST') };
}

async function legeAb(gruppe: RegExp, dateien: File[], bezug: { projektId?: number; anfrageId?: number } = { projektId: 7 }) {
    render(<ToastProvider><ConfirmProvider><DocumentManager {...bezug} /></ConfirmProvider></ToastProvider>);
    fireEvent.click(await screen.findByRole('button', { name: gruppe }));
    const eingaben = document.querySelectorAll<HTMLInputElement>('input[type=file]');
    fireEvent.change(eingaben[eingaben.length - 1], { target: { files: dateien } });
}
const frage = () => screen.findByRole('dialog', { name: 'Frühere Stände aufheben?' });

afterEach(() => vi.unstubAllGlobals());

describe('DocumentManager – frühere Stände beim Hochladen', () => {
    it('fragt einmal für alle Dateien, nennt den Speicher und lädt mit Ständen hoch', async () => {
        const { uploads } = stubbeFetch();
        await legeAb(/Planungsdokumente/, [datei('Kalkulation.xlsx', 3 * MB), datei('Tor.sza', MB), datei('Plan.pdf', 9 * MB)]);
        const dialog = await frage();
        expect(uploads()).toHaveLength(0);
        expect(within(dialog).getAllByRole('listitem').map(li => li.textContent)).toEqual(['Kalkulation.xlsx3,0 MB', 'Tor.sza1,0 MB']);
        expect(dialog).toHaveTextContent('jetzt 4,0 MB, mit Ständen bis zu 20,0 MB mehr.');
        expect(dialog).toHaveTextContent('Die übrige Datei wird normal mit hochgeladen.');
        const primaer = within(dialog).getByRole('button', { name: 'Stände aufheben' });
        expect(primaer).toHaveFocus();
        fireEvent.click(primaer);

        await waitFor(() => expect(uploads()).toHaveLength(1));
        expect(uploads()[0][0]).toBe('/api/projekte/7/dokumente?gruppe=PLANUNGSDOKUMENTE&staende=true');
        expect((uploads()[0][1]!.body as FormData).getAll('datei')).toHaveLength(3);
        expect(screen.queryByRole('dialog')).toBeNull();
        expect(await screen.findAllByText('Stände an')).toHaveLength(2);
        expect(screen.queryByRole('alert')).toBeNull();
    });

    it('„Ohne Stände hochladen“ lädt wie bisher hoch, auch bei Anfragen', async () => {
        const { uploads } = stubbeFetch();
        await legeAb(/Planungsdokumente/, [datei('Kalkulation.xlsx')], { anfrageId: 3 });
        fireEvent.click(within(await frage()).getByRole('button', { name: 'Ohne Stände hochladen' }));
        await waitFor(() => expect(uploads()).toHaveLength(1));
        expect(uploads()[0][0]).toBe('/api/anfragen/3/dokumente?gruppe=PLANUNGSDOKUMENTE');
    });

    it('„Abbrechen“ und Escape laden nichts hoch', async () => {
        const { uploads } = stubbeFetch();
        await legeAb(/Planungsdokumente/, [datei('Kalkulation.xlsx')]);
        fireEvent.click(within(await frage()).getByRole('button', { name: 'Abbrechen' }));
        expect(screen.queryByRole('dialog')).toBeNull();
        const eingaben = document.querySelectorAll<HTMLInputElement>('input[type=file]');
        fireEvent.change(eingaben[eingaben.length - 1], { target: { files: [datei('Kalkulation.xlsx')] } });
        await frage();
        fireEvent.keyDown(document, { key: 'Escape' });
        expect(screen.queryByRole('dialog')).toBeNull();
        expect(uploads()).toHaveLength(0);
    });

    it('begrenzt eine lange Dateiliste', async () => {
        stubbeFetch();
        await legeAb(/Planungsdokumente/, Array.from({ length: 8 }, (_, i) => datei(`Teil-${i}.xlsx`)));
        const dialog = await frage();
        expect(within(dialog).getAllByRole('listitem')).toHaveLength(5);
        expect(dialog).toHaveTextContent('und 3 weitere');
    });

    it.each([
        [/Planungsdokumente/, 'Plan.pdf'],
        [/Diverse Dokumente/, 'Kalkulation.xlsx'],
    ])('fragt in %s bei %s nicht', async (gruppe, name) => {
        const { uploads } = stubbeFetch();
        await legeAb(gruppe, [datei(name)]);
        await waitFor(() => expect(uploads()).toHaveLength(1));
        expect(uploads()[0][0]).not.toContain('staende');
        expect(screen.queryByRole('dialog')).toBeNull();
    });

    it('warnt, wenn das Einschalten der Stände nicht geklappt hat', async () => {
        stubbeFetch({ staendeAktiv: false });
        await legeAb(/Planungsdokumente/, [datei('Kalkulation.xlsx')]);
        fireEvent.click(within(await frage()).getByRole('button', { name: 'Stände aufheben' }));
        expect(await screen.findByRole('alert')).toHaveTextContent('„Kalkulation.xlsx“ ist hochgeladen, frühere Stände werden aber noch nicht aufgehoben.');
        expect(await screen.findByText('Kalkulation.xlsx')).toBeInTheDocument();
    });

    it('öffnet die Ansicht an der Karte und nimmt das Kennzeichen nach dem Ausschalten weg', async () => {
        const AN = { aktiv: true, maxStaende: 5, dateigroesse: MB, zusatzSpeicherMax: 5 * MB, belegterSpeicher: MB, staende: [] };
        const doc = { id: 1, originalDateiname: 'Tor.sza', gespeicherterDateiname: 'abc.sza', url: '/api/dokumente/abc.sza', dokumentGruppe: 'PLANUNGSDOKUMENTE', staendeMoeglich: true, staendeAktiv: true };
        const fetchMock = vi.fn(async (url: string, init?: RequestInit) => new Response(JSON.stringify(
            url.startsWith('/api/datei-staende/abc.sza') ? { ...AN, aktiv: init?.method !== 'PUT' } : [doc])));
        vi.stubGlobal('fetch', fetchMock);
        render(<ToastProvider><ConfirmProvider><DocumentManager projektId={7} /></ConfirmProvider></ToastProvider>);
        fireEvent.click(await screen.findByRole('button', { name: /Planungsdokumente/ }));
        expect(screen.getByText('Stände an')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Tor.sza: Frühere Stände' }));
        fireEvent.click(await screen.findByRole('button', { name: 'Keine Stände mehr aufheben' }));
        fireEvent.click(screen.getByRole('button', { name: 'Stände löschen' }));
        await waitFor(() => expect(screen.queryByText('Stände an')).toBeNull());
    });
});
