/**
 * Startinhalt des Nachrichtenfelds: Signatur erkennen und einrahmen.
 * Anlass: Signaturen aus einem Signatur-Generator tragen „email-signature“ in
 * Bild-Adressen. Das galt fälschlich als vorhandener Rahmen.
 * DSGVO: nur Dummy-Daten.
 */
import { renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useNachricht } from './useNachricht';

const toast = vi.hoisted(() => ({ error: vi.fn(), success: vi.fn(), warning: vi.fn(), info: vi.fn() }));
vi.mock('../../../components/ui/toast', () => ({ useToast: () => toast }));
vi.mock('../../../lib/frontendProfil', () => ({ aktuellesFrontendProfil: () => null }));

const GENERATOR_SIGNATUR = '<table><tbody><tr><td>'
    + '<img src="https://cdn.example.com/tools/email-signature-generator/icons/phone-icon-dark.png" alt="Telefon">'
    + ' Max Mustermann</td></tr></tbody></table>';

let fetchMock: ReturnType<typeof vi.fn>;

beforeEach(() => {
    fetchMock = vi.fn(() => Promise.resolve(new Response(JSON.stringify({ html: GENERATOR_SIGNATUR }), { status: 200 })));
    vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

async function oeffne(optionen: { initialBody: string; replyQuote?: string }) {
    const editor = document.createElement('div');
    const { result } = renderHook(() => useNachricht({
        editorRef: { current: editor },
        initialBody: optionen.initialBody,
        replyQuote: optionen.replyQuote,
        vorgangName: '',
        markDirty: vi.fn(),
        setError: vi.fn(),
    }));
    return { editor, result };
}

describe('useNachricht – Startinhalt', () => {
    it('lädt die Signatur, wenn das Wort nur in einer Bild-Adresse des Startinhalts steht', async () => {
        const { editor } = await oeffne({
            initialBody: '<p>Bild: <img src="https://cdn.example.com/email-signature-generator/logo.png" alt="Logo"></p>',
        });
        await waitFor(() => expect(editor.querySelectorAll('.email-signature')).toHaveLength(1));
        expect(fetchMock).toHaveBeenCalledWith('/api/email/signatures/default');
        expect(editor.querySelectorAll('img[alt="Telefon"]')).toHaveLength(1);
    });

    it('rahmt bei einer Antwort die Generator-Signatur genau einmal ein', async () => {
        const { editor } = await oeffne({ initialBody: '', replyQuote: '<div class="email-quote">Alte Nachricht</div>' });
        await waitFor(() => expect(editor.querySelector('.email-quote')).not.toBeNull());
        expect(editor.querySelectorAll('.email-signature')).toHaveLength(1);
        expect(editor.querySelector('.email-signature img[alt="Telefon"]')).not.toBeNull();
    });

    it('lädt keine zweite Signatur, wenn der Startinhalt schon einen Rahmen hat', async () => {
        const { editor, result } = await oeffne({
            initialBody: '<p>Angebot anbei.</p><div class="email-signature"><p>Max Mustermann</p></div>',
        });
        await waitFor(() => expect(editor.querySelectorAll('.email-signature')).toHaveLength(1));
        expect(fetchMock).not.toHaveBeenCalled();
        expect(result.current.body).toContain('Angebot anbei.');
    });
});
