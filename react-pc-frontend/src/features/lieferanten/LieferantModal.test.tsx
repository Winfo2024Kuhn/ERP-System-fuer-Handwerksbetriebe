import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { LieferantModal } from './LieferantModal';
import type { Lieferant } from '../../types';

const LIEFERANT = { id: 7, lieferantenname: 'Musterbedarf GmbH', vorauskasse: true } as unknown as Lieferant;

describe('LieferantModal – Haken „Wird immer im Voraus bezahlt“', () => {
    it('erklärt im Info-Knopf, dass nur neue Rechnungen betroffen sind', async () => {
        const user = userEvent.setup();
        render(<ToastProvider><LieferantModal lieferant={LIEFERANT} onClose={vi.fn()} onSave={vi.fn()} /></ToastProvider>);

        expect(screen.getByRole('checkbox', { name: /Wird immer im Voraus bezahlt/ })).toBeChecked();
        await user.click(screen.getByRole('button', { name: 'Mehr zu: Vorauskasse' }));

        const info = await screen.findByRole('dialog', { name: 'Vorauskasse' });
        expect(info).toHaveTextContent('beim Eingang automatisch als bezahlt markiert');
        expect(info).toHaveTextContent('Gilt nur für neue Rechnungen.');
        expect(screen.getByRole('checkbox', { name: /Wird immer im Voraus bezahlt/ })).toBeChecked();
    });
});

describe('LieferantModal – Haupt-E-Mail', () => {
    const MIT_ADRESSEN = {
        id: 8, lieferantenname: 'Musterstahl GmbH', kundenEmails: ['info@musterstahl.example', 'sst@musterstahl.example'],
    } as unknown as Lieferant;

    function rendern(lieferant: Lieferant) {
        const onSave = vi.fn();
        render(<ToastProvider><LieferantModal lieferant={lieferant} onClose={vi.fn()} onSave={onSave} /></ToastProvider>);
        return { onSave, user: userEvent.setup() };
    }

    it('zeigt die erste Adresse als Haupt-E-Mail und ältere Adressen nur zum Entfernen', () => {
        rendern(MIT_ADRESSEN);
        expect(screen.getByRole('dialog', { name: 'Lieferant bearbeiten' })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Schließen' })).toBeInTheDocument();
        expect(screen.getByLabelText('Haupt-E-Mail')).toHaveValue('info@musterstahl.example');
        expect(screen.getByLabelText('Haupt-E-Mail')).toHaveAttribute('type', 'email');
        expect(screen.getByRole('list', { name: 'Weitere Adressen' })).toHaveTextContent('sst@musterstahl.example');
        expect(screen.queryByRole('button', { name: 'Hinzufügen' })).not.toBeInTheDocument();
        expect(screen.queryByPlaceholderText('neue@adresse.de')).not.toBeInTheDocument();
    });

    it('blendet „Weitere Adressen“ aus, wenn es keine gibt', () => {
        rendern({ ...MIT_ADRESSEN, kundenEmails: ['info@musterstahl.example'] } as Lieferant);
        expect(screen.queryByText('Weitere Adressen')).not.toBeInTheDocument();
    });

    it('speichert die geänderte Haupt-E-Mail vorn, ohne info@ dazuzuerfinden', async () => {
        const { onSave, user } = rendern(MIT_ADRESSEN);
        const feld = screen.getByLabelText('Haupt-E-Mail');
        await user.clear(feld);
        await user.type(feld, 'bestellung@musterstahl.example');
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(onSave).toHaveBeenCalledWith(expect.objectContaining({
            kundenEmails: ['bestellung@musterstahl.example', 'sst@musterstahl.example'],
        }));
    });

    it('entfernt eine weitere Adresse per X', async () => {
        const { onSave, user } = rendern(MIT_ADRESSEN);
        await user.click(screen.getByRole('button', { name: 'sst@musterstahl.example entfernen' }));
        expect(screen.queryByText('Weitere Adressen')).not.toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(onSave).toHaveBeenCalledWith(expect.objectContaining({ kundenEmails: ['info@musterstahl.example'] }));
    });

    it('lässt bei leerer Haupt-E-Mail keine weitere Adresse nachrücken', async () => {
        const { onSave, user } = rendern(MIT_ADRESSEN);
        await user.clear(screen.getByLabelText('Haupt-E-Mail'));
        expect(screen.getByLabelText('Haupt-E-Mail')).toHaveValue('');
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(onSave).toHaveBeenCalledWith(expect.objectContaining({ kundenEmails: ['sst@musterstahl.example'] }));
    });

    it('erklärt eine ungültige Adresse am Feld und speichert sie nicht', async () => {
        const { onSave, user } = rendern(MIT_ADRESSEN);
        const feld = screen.getByLabelText('Haupt-E-Mail');
        await user.clear(feld);
        await user.type(feld, 'info@musterstahl');
        await user.tab();
        const meldung = 'Die Haupt-E-Mail sieht nicht richtig aus (Beispiel: info@firma.de).';
        expect(feld).toHaveAttribute('aria-invalid', 'true');
        expect(feld).toHaveAccessibleDescription(meldung);

        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(onSave).not.toHaveBeenCalled();
        expect(feld).toHaveFocus();
        expect(await screen.findAllByText(meldung)).toHaveLength(2);
    });

    it('erklärt im Info-Knopf Zuordnung und Endung für Ansprechpartner', async () => {
        const { user } = rendern(MIT_ADRESSEN);
        await user.click(screen.getByRole('button', { name: 'Mehr zu: Haupt-E-Mail' }));
        const info = await screen.findByRole('dialog', { name: 'Haupt-E-Mail' });
        expect(info).toHaveTextContent('von den Adressen der Ansprechpartner');
        expect(info).toHaveTextContent('Bei Endungen wie gmail.com oder gmx.de zählt nur die genaue Adresse.');
        expect(info).toHaveTextContent('Hat der Lieferant mehrere Endungen, wählst du sie rechts daneben aus.');
        expect(info).toHaveTextContent('danach steht sie zur Auswahl');
    });
});
