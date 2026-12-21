import type { ReactNode } from 'react';
import { act, renderHook, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { useEmailVorlagen } from './useEmailVorlagen';
import type { EmailTemplate } from './typen';

// DSGVO: nur Dummy-Daten.
const VORLAGE: EmailTemplate = {
  id: 1,
  dokumentTyp: 'RECHNUNG',
  kategorie: 'DOKUMENT',
  name: 'Rechnung Standard',
  subjectTemplate: 'Rechnung {{DOKUMENTNUMMER}}',
  htmlBody: '<p>{{ANREDE}}</p>',
  aktiv: true
};

function antwort(body: unknown, status = 200) {
  return new Response(body === null ? null : JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function huelle({ children }: { children: ReactNode }) {
  return (
    <ToastProvider>
      <ConfirmProvider>{children}</ConfirmProvider>
    </ToastProvider>
  );
}

const LADEFEHLER = 'Die Mailtexte konnten nicht geladen werden. Prüfe die Verbindung und lade neu.';
const METAFEHLER = 'Dokumenttypen und Platzhalter konnten nicht geladen werden. Prüfe die Verbindung und lade die Seite neu.';

let fetchMock: ReturnType<typeof vi.fn>;
let speicherStatus = 200;
let loeschStatus = 204;

describe('useEmailVorlagen', () => {
  beforeEach(() => {
    speicherStatus = 200;
    loeschStatus = 204;
    fetchMock = vi.fn((url: string, init?: RequestInit) => {
      if (init?.method === 'DELETE') return Promise.resolve(antwort(null, loeschStatus));
      if (init?.method === 'PUT' || init?.method === 'POST') {
        return Promise.resolve(antwort(speicherStatus === 200 ? { ...VORLAGE, id: 1 } : null, speicherStatus));
      }
      if (url === '/api/email-textvorlagen') return Promise.resolve(antwort([VORLAGE]));
      if (url === '/api/email-textvorlagen/dokumenttypen') return Promise.resolve(antwort([{ value: 'RECHNUNG', label: 'Rechnung' }]));
      if (url === '/api/email-textvorlagen/placeholders') return Promise.resolve(antwort([{ token: '{{ANREDE}}', label: 'Anrede' }]));
      return Promise.resolve(antwort([]));
    });
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('lädt Vorlagen, Dokumenttypen und Platzhalter und wählt die erste Vorlage', async () => {
    const { result } = renderHook(() => useEmailVorlagen(), { wrapper: huelle });

    await waitFor(() => expect(result.current.templates).toHaveLength(1));
    expect(result.current.selectedId).toBe(1);
    await waitFor(() => expect(result.current.dokumenttypOptions).toHaveLength(1));
    expect(result.current.placeholders).toEqual([{ token: '{{ANREDE}}', label: 'Anrede' }]);
  });

  it('speichert nicht ohne Anzeigenamen und sagt warum', async () => {
    const { result } = renderHook(() => useEmailVorlagen(), { wrapper: huelle });
    await waitFor(() => expect(result.current.templates).toHaveLength(1));

    await act(() => result.current.saveTemplate({ ...VORLAGE, name: '  ' }));

    expect(await screen.findByText('Bitte einen Anzeigenamen eingeben.')).toBeInTheDocument();
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'PUT')).toBe(false);
  });

  it('speichert eine bestehende Vorlage per PUT und schließt das Formular', async () => {
    const { result } = renderHook(() => useEmailVorlagen(), { wrapper: huelle });
    await waitFor(() => expect(result.current.templates).toHaveLength(1));
    act(() => result.current.setEditing({ ...VORLAGE }));

    await act(() => result.current.saveTemplate({ ...VORLAGE, name: ' Neu ' }));

    const put = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT');
    expect(put?.[0]).toBe('/api/email-textvorlagen/1');
    expect(JSON.parse(String(put?.[1]?.body))).toMatchObject({ name: 'Neu', dokumentTyp: 'RECHNUNG', kategorie: 'DOKUMENT', aktiv: true });
    expect(result.current.editing).toBeNull();
    expect(await screen.findByText('Vorlage gespeichert.')).toBeInTheDocument();
  });

  it('legt eine neue Vorlage per POST an', async () => {
    const { result } = renderHook(() => useEmailVorlagen(), { wrapper: huelle });
    await waitFor(() => expect(result.current.templates).toHaveLength(1));

    await act(() => result.current.saveTemplate({ ...VORLAGE, id: undefined }));

    const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
    expect(post?.[0]).toBe('/api/email-textvorlagen');
  });

  it('meldet einen doppelten Dokumenttyp (409) verständlich', async () => {
    speicherStatus = 409;
    const { result } = renderHook(() => useEmailVorlagen(), { wrapper: huelle });
    await waitFor(() => expect(result.current.templates).toHaveLength(1));

    await act(() => result.current.saveTemplate(VORLAGE));

    expect(await screen.findByText(/Möglicherweise existiert bereits eine Vorlage/)).toBeInTheDocument();
  });

  it('meldet fehlende Rechte (403) beim Speichern', async () => {
    speicherStatus = 403;
    const { result } = renderHook(() => useEmailVorlagen(), { wrapper: huelle });
    await waitFor(() => expect(result.current.templates).toHaveLength(1));

    await act(() => result.current.saveTemplate(VORLAGE));

    expect(await screen.findByText('Nur Admins können Mailtexte ändern.')).toBeInTheDocument();
  });

  it('löscht erst nach Bestätigung, wählt neu und meldet Erfolg', async () => {
    const user = userEvent.setup();
    const { result } = renderHook(() => useEmailVorlagen(), { wrapper: huelle });
    await waitFor(() => expect(result.current.selectedId).toBe(1));
    const ladenVorher = fetchMock.mock.calls.filter(([url, init]) => url === '/api/email-textvorlagen' && !init).length;

    let laeuft: Promise<void> = Promise.resolve();
    act(() => {
      laeuft = result.current.deleteTemplate({ ...VORLAGE, id: 'a/1', name: 'Rechnung Standard' });
    });
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText(/Rechnung Standard/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Löschen' }));
    await act(() => laeuft);

    expect(fetchMock).toHaveBeenCalledWith('/api/email-textvorlagen/a%2F1', { method: 'DELETE' });
    expect(fetchMock.mock.calls.filter(([url, init]) => url === '/api/email-textvorlagen' && !init).length).toBe(ladenVorher + 1);
    expect(await screen.findByText('Vorlage gelöscht.')).toBeInTheDocument();
  });

  it('setzt die Auswahl der gelöschten Vorlage zurück', async () => {
    const user = userEvent.setup();
    const { result } = renderHook(() => useEmailVorlagen(), { wrapper: huelle });
    await waitFor(() => expect(result.current.selectedId).toBe(1));
    // Nach dem Löschen liefert der Server keine Vorlage mehr.
    fetchMock.mockImplementation((url: string, init?: RequestInit) =>
      Promise.resolve(init?.method === 'DELETE' ? antwort(null, 204) : antwort([]))
    );

    let laeuft: Promise<void> = Promise.resolve();
    act(() => {
      laeuft = result.current.deleteTemplate(VORLAGE);
    });
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Löschen' }));
    await act(() => laeuft);

    expect(result.current.selectedId).toBeNull();
    expect(result.current.templates).toEqual([]);
  });

  it('löscht nichts, wenn die Rückfrage abgebrochen wird', async () => {
    const user = userEvent.setup();
    const { result } = renderHook(() => useEmailVorlagen(), { wrapper: huelle });
    await waitFor(() => expect(result.current.templates).toHaveLength(1));

    let laeuft: Promise<void> = Promise.resolve();
    act(() => {
      laeuft = result.current.deleteTemplate(VORLAGE);
    });
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Abbrechen' }));
    await act(() => laeuft);

    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'DELETE')).toBe(false);
    expect(result.current.selectedId).toBe(1);
  });

  it.each([
    [403, 'Nur Admins können Mailtexte ändern.'],
    [500, 'Die Vorlage konnte nicht gelöscht werden.']
  ])('meldet einen Fehler %i beim Löschen als Toast', async (status, meldung) => {
    loeschStatus = status;
    const user = userEvent.setup();
    const { result } = renderHook(() => useEmailVorlagen(), { wrapper: huelle });
    await waitFor(() => expect(result.current.templates).toHaveLength(1));

    let laeuft: Promise<void> = Promise.resolve();
    act(() => {
      laeuft = result.current.deleteTemplate(VORLAGE);
    });
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Löschen' }));
    await act(() => laeuft);

    expect(await screen.findByText(meldung)).toBeInTheDocument();
    expect(result.current.selectedId).toBe(1);
  });

  it.each([
    ['Netzwerkfehler', () => Promise.reject(new TypeError('Failed to fetch'))],
    ['HTTP-Fehler', () => Promise.resolve(antwort({ message: 'kaputt' }, 500))]
  ])('meldet per Toast, wenn die Mailtexte nicht laden (%s), und merkt sich den Fehler', async (_fall, liste) => {
    const standard = fetchMock.getMockImplementation()!;
    fetchMock.mockImplementation((url: string, init?: RequestInit) =>
      url === '/api/email-textvorlagen' && !init ? liste() : standard(url, init)
    );
    const { result } = renderHook(() => useEmailVorlagen(), { wrapper: huelle });

    expect(await screen.findByText(LADEFEHLER)).toBeInTheDocument();
    // Der Toast kann vor dem Hook-Render erscheinen: auf den Zustand warten.
    await waitFor(() => expect(result.current.ladeFehler).toBe(true));
    expect(result.current.templates).toEqual([]);
  });

  it('nimmt die gelöschte Vorlage aus der Liste und behält den Rest, wenn das Nachladen scheitert', async () => {
    const user = userEvent.setup();
    const ZWEITE: EmailTemplate = { ...VORLAGE, id: 2, dokumentTyp: 'ANGEBOT', name: 'Angebot Standard' };
    const standard = fetchMock.getMockImplementation()!;
    fetchMock.mockImplementation((url: string, init?: RequestInit) =>
      url === '/api/email-textvorlagen' && !init ? Promise.resolve(antwort([VORLAGE, ZWEITE])) : standard(url, init)
    );
    const { result } = renderHook(() => useEmailVorlagen(), { wrapper: huelle });
    await waitFor(() => expect(result.current.templates).toHaveLength(2));
    expect(result.current.ladeFehler).toBe(false);
    fetchMock.mockImplementation((url: string, init?: RequestInit) =>
      Promise.resolve(init?.method === 'DELETE' ? antwort(null, 204) : antwort({ message: 'kaputt' }, 503))
    );

    let laeuft: Promise<void> = Promise.resolve();
    act(() => {
      laeuft = result.current.deleteTemplate(VORLAGE);
    });
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Löschen' }));
    await act(() => laeuft);

    expect(await screen.findByText(LADEFEHLER)).toBeInTheDocument();
    expect(result.current.templates.map((t) => t.id)).toEqual([2]);
  });

  it('lädt nach einem Fehler über neuLaden erneut', async () => {
    const standard = fetchMock.getMockImplementation()!;
    let kaputt = true;
    fetchMock.mockImplementation((url: string, init?: RequestInit) =>
      url === '/api/email-textvorlagen' && !init && kaputt ? Promise.resolve(antwort(null, 500)) : standard(url, init)
    );
    const { result } = renderHook(() => useEmailVorlagen(), { wrapper: huelle });
    await waitFor(() => expect(result.current.ladeFehler).toBe(true));

    kaputt = false;
    await act(() => result.current.neuLaden());

    expect(result.current.ladeFehler).toBe(false);
    expect(result.current.templates).toHaveLength(1);
  });

  it.each([
    ['Dokumenttypen', '/api/email-textvorlagen/dokumenttypen'],
    ['Platzhalter', '/api/email-textvorlagen/placeholders']
  ])('meldet per Toast, wenn %s nicht laden', async (_fall, kaputt) => {
    const standard = fetchMock.getMockImplementation()!;
    fetchMock.mockImplementation((url: string, init?: RequestInit) =>
      url === kaputt ? Promise.resolve(antwort(null, 500)) : standard(url, init)
    );
    renderHook(() => useEmailVorlagen(), { wrapper: huelle });

    expect(await screen.findByText(METAFEHLER)).toBeInTheDocument();
  });

  it('meldet einen Netzwerkfehler bei Dokumenttypen und Platzhaltern nur einmal', async () => {
    const standard = fetchMock.getMockImplementation()!;
    fetchMock.mockImplementation((url: string, init?: RequestInit) =>
      url === '/api/email-textvorlagen' ? standard(url, init) : Promise.reject(new TypeError('Failed to fetch'))
    );
    renderHook(() => useEmailVorlagen(), { wrapper: huelle });

    expect(await screen.findAllByText(METAFEHLER)).toHaveLength(1);
  });

  it('ignoriert Vorlagen ohne ID beim Löschen', async () => {
    const { result } = renderHook(() => useEmailVorlagen(), { wrapper: huelle });
    await waitFor(() => expect(result.current.templates).toHaveLength(1));

    await act(() => result.current.deleteTemplate({ ...VORLAGE, id: undefined }));

    expect(screen.queryByRole('dialog')).toBeNull();
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'DELETE')).toBe(false);
  });
});
