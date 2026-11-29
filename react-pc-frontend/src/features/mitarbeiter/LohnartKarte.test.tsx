import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { LohnartKarte, type LohnartFormular } from './LohnartKarte';

let grenzenAbrufe = 0;
let grenzenStatus = 200;
beforeEach(() => {
    grenzenAbrufe = 0;
    grenzenStatus = 200;
    vi.stubGlobal('fetch', vi.fn(async (url: string) => {
        if (String(url).endsWith('/api/lohn-stammdaten/minijob-grenzen')) {
            grenzenAbrufe += 1;
            if (grenzenStatus !== 200) return new Response('{}', { status: grenzenStatus });
            return new Response(JSON.stringify([{ id: 2, gueltigAb: '2026-01-01', betragMonat: 603 }, { id: 3, gueltigAb: '2099-01-01', betragMonat: 999 }]), { status: 200 });
        }
        return new Response('{}', { status: 404 });
    }));
});
afterEach(() => vi.unstubAllGlobals());

function Rahmen({ start, onAenderung }: { start: LohnartFormular; onAenderung?: (f: LohnartFormular) => void }) {
    const [formular, setFormular] = useState(start);
    return <LohnartKarte formular={formular} onChange={teil => setFormular(f => { const neu = { ...f, ...teil }; onAenderung?.(neu); return neu; })} />;
}
const zeichne = (start: LohnartFormular, onAenderung?: (f: LohnartFormular) => void) =>
    render(<ToastProvider><Rahmen start={start} onAenderung={onAenderung} /></ToastProvider>);

describe('LohnartKarte', () => {
    it('zeigt beim Stundenlohn nur das Stundenlohn-Feld und die Info-Knöpfe', () => {
        zeichne({ lohnart: 'STUNDENLOHN', stundenlohn: '18', beschaeftigungsart: 'REGULAER' });
        expect(screen.getByRole('radio', { name: 'Stundenlohn' })).toHaveAttribute('aria-checked', 'true');
        expect(screen.getByRole('textbox', { name: /Stundenlohn/ })).toHaveValue('18');
        expect(screen.queryByRole('textbox', { name: 'Monatslohn (€)' })).toBeNull();
        expect(screen.getByRole('button', { name: 'Mehr zu: Lohn' })).toBeVisible();
        expect(screen.getByRole('button', { name: 'Mehr zu: Keine verkaufbaren Stunden' })).toBeVisible();
    });

    it('sperrt die Minijob-Grenze außer bei Anstellungsart Minijob und sagt warum', async () => {
        zeichne({ lohnart: 'STUNDENLOHN', beschaeftigungsart: 'REGULAER' });
        const minijob = screen.getByRole('radio', { name: 'Minijob-Grenze' });
        expect(minijob).toHaveAttribute('aria-disabled', 'true');
        expect(minijob).toHaveAttribute('title', 'Die Minijob-Grenze geht nur bei Anstellungsart Minijob.');
        await userEvent.click(minijob);
        expect(minijob).toHaveAttribute('aria-checked', 'false');
    });

    it('fragt beim festen Monatslohn den Betrag ab', async () => {
        const aenderungen = vi.fn();
        zeichne({ lohnart: 'STUNDENLOHN', beschaeftigungsart: 'REGULAER' }, aenderungen);
        await userEvent.click(screen.getByRole('radio', { name: 'Fester Monatslohn' }));
        await userEvent.type(screen.getByRole('textbox', { name: 'Monatslohn (€)' }), '2500');
        expect(aenderungen).toHaveBeenLastCalledWith(expect.objectContaining({ lohnart: 'MONATSLOHN', festerMonatslohn: '2500' }));
        expect(screen.queryByRole('textbox', { name: /Stundenlohn/ })).toBeNull();
    });

    it('zeigt bei der Minijob-Grenze den heute gültigen Betrag', async () => {
        zeichne({ lohnart: 'MINIJOB_GRENZE', beschaeftigungsart: 'MINIJOB' });
        expect(await screen.findByText((_, el) => el?.tagName === 'DIV' && /^Zurzeit 603,00\s€ im Monat/.test(el.textContent ?? ''))).toBeVisible();
        expect(grenzenAbrufe).toBe(1);
    });

    it('fällt ohne Recht auf die Lohn-Stammdaten still auf den Monatslohn des Servers zurück', async () => {
        grenzenStatus = 403;
        zeichne({ lohnart: 'MINIJOB_GRENZE', beschaeftigungsart: 'MINIJOB', monatslohnAktuell: 603 });
        expect(await screen.findByText((_, el) => el?.tagName === 'DIV' && /^Zurzeit 603,00\s€ im Monat/.test(el.textContent ?? ''))).toBeVisible();
        expect(screen.queryByRole('alert')).toBeNull();
    });

    it('warnt, wenn die Anstellungsart nicht mehr Minijob ist', () => {
        zeichne({ lohnart: 'MINIJOB_GRENZE', beschaeftigungsart: 'REGULAER' });
        expect(screen.getByText(/Die Minijob-Grenze geht nur bei Anstellungsart Minijob\. Bitte eine andere Lohnart wählen\./)).toBeVisible();
    });

    it('schaltet „Keine verkaufbaren Stunden“ um', async () => {
        const aenderungen = vi.fn();
        zeichne({ lohnart: 'STUNDENLOHN', beschaeftigungsart: 'MINIJOB', keineVerkaufbarenStunden: false }, aenderungen);
        const schalter = screen.getByRole('switch', { name: 'Keine verkaufbaren Stunden (z. B. Büro)' });
        await userEvent.click(schalter);
        expect(schalter).toHaveAttribute('aria-checked', 'true');
        expect(aenderungen).toHaveBeenLastCalledWith(expect.objectContaining({ keineVerkaufbarenStunden: true }));
    });

    it('blendet bei Geschäftsführern die Lohnart aus, dort zählt der Wunschlohn', () => {
        zeichne({ lohnart: 'MONATSLOHN', festerMonatslohn: '3000', istGeschaeftsfuehrer: true, beschaeftigungsart: 'GF_SV_FREI' });
        expect(screen.queryByRole('radiogroup', { name: 'Lohnart' })).toBeNull();
        expect(screen.getByText(/Bei Geschäftsführern rechnet der Stundensatz-Rechner mit dem Wunschlohn/)).toBeVisible();
        expect(screen.getByRole('switch', { name: 'Keine verkaufbaren Stunden (z. B. Büro)' })).toBeVisible();
    });

    it('sperrt den Stundenlohn bei bestehenden Mitarbeitern mit Hinweis auf den Verlauf', () => {
        zeichne({ id: 4, lohnart: 'STUNDENLOHN', stundenlohn: '18', beschaeftigungsart: 'REGULAER' });
        expect(screen.getByRole('textbox', { name: 'Aktueller Stundenlohn (€)' })).toBeDisabled();
        expect(screen.getByText(/Stundenlohn-Verlauf/)).toBeVisible();
    });
});
