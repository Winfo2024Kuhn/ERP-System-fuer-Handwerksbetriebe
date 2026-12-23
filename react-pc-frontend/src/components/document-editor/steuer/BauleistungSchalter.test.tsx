import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { BauleistungSchalter } from './BauleistungSchalter';

const NAME = 'Bauleistung an Baubetrieb (§ 13b)';
const basis = { lage: { aktiv: false, sperrgrund: null }, stelltUm: false, beschaeftigt: false, onUmstellen: vi.fn() };
const schalter = () => screen.getByRole('switch', { name: NAME });

describe('BauleistungSchalter', () => {
    it.each([
        ['einschalten', false, 'BAULEISTUNG_13B'],
        ['ausschalten', true, 'REGEL'],
    ] as const)('%s nennt die neue Steuerart', async (_, aktiv, ziel) => {
        const onUmstellen = vi.fn();
        render(<BauleistungSchalter {...basis} lage={{ aktiv, sperrgrund: null }} onUmstellen={onUmstellen} />);
        expect(schalter()).toHaveAttribute('aria-checked', String(aktiv));
        await userEvent.click(schalter());
        expect(onUmstellen).toHaveBeenCalledExactlyOnceWith(ziel);
    });

    it('sperrt mit sichtbarem Grund, den auch der Screenreader vorliest', async () => {
        const onUmstellen = vi.fn();
        const grund = 'Geht nur bei Kunden, die als Firma angelegt sind.';
        render(<BauleistungSchalter {...basis} lage={{ aktiv: false, sperrgrund: grund }} onUmstellen={onUmstellen} />);
        expect(screen.getByText(grund)).toBeVisible();
        expect(schalter()).toBeDisabled();
        expect(schalter()).toHaveAccessibleDescription(grund);
        await userEvent.click(schalter());
        expect(onUmstellen).not.toHaveBeenCalled();
    });

    it('zeigt ohne Lage nichts', () => {
        const { container } = render(<BauleistungSchalter {...basis} lage={null} />);
        expect(container).toBeEmptyDOMElement();
    });

    it('sperrt beim Umstellen mit Ladekreis, beim Speichern ohne', () => {
        const { container, rerender } = render(<BauleistungSchalter {...basis} stelltUm />);
        expect(schalter()).toBeDisabled();
        expect(container.querySelector('.motion-safe\\:animate-spin')).not.toBeNull();

        rerender(<BauleistungSchalter {...basis} beschaeftigt />);
        expect(schalter()).toBeDisabled();
        expect(container.querySelector('.motion-safe\\:animate-spin')).toBeNull();
    });

    it('erklärt im Info-Button Hintergrund und Wirkung', async () => {
        render(<BauleistungSchalter {...basis} />);
        await userEvent.click(screen.getByRole('button', { name: `Mehr zu: ${NAME}` }));
        expect(screen.getByText('Das Dokument hat keine Umsatzsteuer mehr. Unter der Summe steht der Pflichtsatz zur Steuerschuldnerschaft, auch in der E-Rechnung. Was du daraus erstellst, übernimmt die Einstellung.')).toBeInTheDocument();
        expect(screen.getByText('Dein Kunde führt die Umsatzsteuer selbst ans Finanzamt ab. Das gilt nur, wenn er selbst Bauleistungen erbringt. Lass dir dafür seine Bescheinigung USt 1 TG vom Finanzamt geben. Bereits verschickte Rechnungen ändern sich nicht.')).toBeInTheDocument();
    });
});
