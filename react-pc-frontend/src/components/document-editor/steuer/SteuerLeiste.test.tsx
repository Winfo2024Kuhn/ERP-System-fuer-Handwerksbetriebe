import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { SteuerLeiste } from './SteuerLeiste';
import { BAULEISTUNG, KLEINUNTERNEHMER, REGEL } from './steuerTestHilfe';

const basis = {
    steuer: REGEL, fehler: null, onNeuLaden: vi.fn(),
    vorschlag: null, vorschlagGrund: null, sperrgrund: null, stelltUm: false, umstellenGesperrt: false, onUmstellen: vi.fn(),
};

describe('SteuerLeiste', () => {
    it('zeigt nichts, wenn die Umsatzsteuer zur Firma passt', () => {
        const { container } = render(<SteuerLeiste {...basis} />);
        expect(container).toBeEmptyDOMElement();
    });

    it('bietet das Umstellen auf Kleinunternehmer an', async () => {
        const onUmstellen = vi.fn();
        render(<SteuerLeiste {...basis} vorschlag="KLEINUNTERNEHMER" onUmstellen={onUmstellen} />);
        expect(screen.getByText('Dieses Dokument rechnet noch mit 19 % Umsatzsteuer. Unter Firma ist Kleinunternehmer eingestellt.')).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Umsatzsteuer umstellen' }));
        expect(onUmstellen).toHaveBeenCalledTimes(1);
    });

    it('sperrt beim Speichern nur, der Ladekreis gehört zum Umstellen', () => {
        const { container, rerender } = render(<SteuerLeiste {...basis} vorschlag="KLEINUNTERNEHMER" beschaeftigt />);
        expect(screen.getByRole('button', { name: 'Umsatzsteuer umstellen' })).toBeDisabled();
        expect(container.querySelector('.motion-safe\\:animate-spin')).toBeNull();

        rerender(<SteuerLeiste {...basis} vorschlag="KLEINUNTERNEHMER" stelltUm />);
        expect(screen.getByRole('button', { name: 'Umsatzsteuer umstellen' })).toBeDisabled();
        expect(container.querySelector('.motion-safe\\:animate-spin')).not.toBeNull();
    });

    it('bietet auch den Weg zurück an', () => {
        render(<SteuerLeiste {...basis} steuer={KLEINUNTERNEHMER} vorschlag="REGEL" />);
        expect(screen.getByText('Dieses Dokument rechnet noch ohne Umsatzsteuer (§ 19). Unter Firma ist Kleinunternehmer nicht eingestellt.')).toBeInTheDocument();
    });

    it.each([
        ['ERSATZRECHNUNG', 'KLEINUNTERNEHMER', 0.19, 'Diese Rechnung hat die 19 % Umsatzsteuer der stornierten Rechnung übernommen. Unter Firma ist Kleinunternehmer eingestellt.'],
        ['ERSATZRECHNUNG', 'KLEINUNTERNEHMER', 0.16, 'Diese Rechnung hat die 16 % Umsatzsteuer der stornierten Rechnung übernommen. Unter Firma ist Kleinunternehmer eingestellt.'],
        ['ERSATZRECHNUNG', 'REGEL', 0, 'Diese Rechnung ist ohne Umsatzsteuer (§ 19), wie die stornierte Rechnung. Unter Firma ist Kleinunternehmer nicht eingestellt.'],
        ['VORGANG', 'KLEINUNTERNEHMER', 0.19, 'In diesem Auftrag gibt es schon eine Rechnung ohne Umsatzsteuer (§ 19). Stell dieses Dokument genauso ein.'],
        ['VORGANG', 'REGEL', 0, 'In diesem Auftrag gibt es schon eine Rechnung mit Umsatzsteuer. Stell dieses Dokument genauso ein.'],
        ['FIRMENEINSTELLUNG', 'KLEINUNTERNEHMER', 0.1353, 'Dieses Dokument rechnet noch mit 13,53 % Umsatzsteuer. Unter Firma ist Kleinunternehmer eingestellt.'],
        ['FIRMENEINSTELLUNG', 'REGEL', 0, 'Dieses Dokument rechnet noch ohne Umsatzsteuer (§ 19). Unter Firma ist Kleinunternehmer nicht eingestellt.'],
    ] as const)('nennt den Grund %s mit Ziel %s (Satz %s)', (vorschlagGrund, vorschlag, satz, text) => {
        const steuer = satz === 0 ? KLEINUNTERNEHMER : { ...REGEL, satz };
        render(<SteuerLeiste {...basis} steuer={steuer} vorschlag={vorschlag} vorschlagGrund={vorschlagGrund} />);
        expect(screen.getByText(text)).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Umsatzsteuer umstellen' })).toBeEnabled();
    });

    it.each([
        ['VORGANG', REGEL, 'BAULEISTUNG_13B', 'In diesem Auftrag gibt es schon eine Rechnung ohne Umsatzsteuer (§ 13b). Stell dieses Dokument genauso ein.'],
        ['VORGANG', BAULEISTUNG, 'REGEL', 'In diesem Auftrag gibt es schon eine Rechnung mit Umsatzsteuer. Stell dieses Dokument genauso ein.'],
        ['VORGANG', BAULEISTUNG, 'KLEINUNTERNEHMER', 'In diesem Auftrag gibt es schon eine Rechnung ohne Umsatzsteuer (§ 19). Stell dieses Dokument genauso ein.'],
        ['ERSATZRECHNUNG', BAULEISTUNG, 'KLEINUNTERNEHMER', 'Diese Rechnung ist ohne Umsatzsteuer (§ 13b), wie die stornierte Rechnung. Unter Firma ist Kleinunternehmer eingestellt.'],
        ['FIRMENEINSTELLUNG', BAULEISTUNG, 'KLEINUNTERNEHMER', 'Dieses Dokument rechnet noch ohne Umsatzsteuer (§ 13b). Unter Firma ist Kleinunternehmer eingestellt.'],
    ] as const)('§ 13b: Grund %s nennt den Paragrafen, damit „ohne“ eindeutig ist', (vorschlagGrund, steuer, vorschlag, text) => {
        render(<SteuerLeiste {...basis} steuer={steuer} vorschlag={vorschlag} vorschlagGrund={vorschlagGrund} />);
        expect(screen.getByText(text)).toBeInTheDocument();
    });

    it('sperrt den Knopf mit sichtbarem Sperrgrund', () => {
        render(<SteuerLeiste {...basis} vorschlag="KLEINUNTERNEHMER" sperrgrund="In diesem Auftrag gibt es schon eine Rechnung mit anderer Umsatzsteuer." />);
        const knopf = screen.getByRole('button', { name: 'Umsatzsteuer umstellen' });
        expect(knopf).toBeDisabled();
        expect(knopf).toHaveAccessibleDescription('In diesem Auftrag gibt es schon eine Rechnung mit anderer Umsatzsteuer.');
    });

    it('sperrt den Knopf, solange das Dokument nur gelesen werden kann', () => {
        render(<SteuerLeiste {...basis} vorschlag="KLEINUNTERNEHMER" umstellenGesperrt />);
        expect(screen.getByRole('button', { name: 'Umsatzsteuer umstellen' })).toBeDisabled();
        expect(screen.getByText('Umstellen geht nur, solange du das Dokument bearbeitest.')).toBeInTheDocument();
    });

    it('meldet, dass die Umsatzsteuer fehlt, mit „Neu laden“', async () => {
        const onNeuLaden = vi.fn();
        render(<SteuerLeiste {...basis} steuer={null} fehler="Keine Verbindung zum Server." onNeuLaden={onNeuLaden} />);
        expect(screen.getByRole('alert')).toHaveTextContent('Keine Verbindung zum Server. Bis dahin gibt es keine Summe, kein PDF und keinen Versand.');
        await userEvent.click(screen.getByRole('button', { name: 'Neu laden' }));
        expect(onNeuLaden).toHaveBeenCalledTimes(1);
    });
});
