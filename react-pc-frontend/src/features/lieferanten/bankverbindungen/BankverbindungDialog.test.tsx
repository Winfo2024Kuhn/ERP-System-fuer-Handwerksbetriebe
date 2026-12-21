import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { BankverbindungDialog } from './BankverbindungDialog';
import type { LieferantBankverbindung } from './bankverbindung';

function zeige(bankverbindung: LieferantBankverbindung | null = null, darfBestaetigen = true) {
    const onSpeichern = vi.fn().mockResolvedValue(true);
    const onSchliessen = vi.fn();
    render(<BankverbindungDialog bankverbindung={bankverbindung} darfBestaetigen={darfBestaetigen} speichert={false}
        onSpeichern={onSpeichern} onSchliessen={onSchliessen} />);
    return { onSpeichern, onSchliessen, iban: () => screen.getByRole('textbox', { name: /IBAN/ }) };
}

describe('BankverbindungDialog', () => {
    it('setzt beim Tippen Vierergruppen und prüft die IBAN sofort', async () => {
        const { iban } = zeige();
        expect(screen.getByRole('dialog', { name: 'Bankverbindung hinzufügen' })).toBeInTheDocument();
        await userEvent.type(iban(), 'de03120300000000202051');
        expect(iban()).toHaveValue('DE03 1203 0000 0000 2020 51');
        expect(screen.getByText(/Prüfziffer stimmt nicht/)).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();

        await userEvent.clear(iban());
        await userEvent.type(iban(), 'DE02120300000000202051');
        expect(screen.getByText('IBAN stimmt · Deutschland')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeEnabled();
    });

    it('meldet eine zu kurze IBAN erst nach dem Verlassen des Feldes', async () => {
        const { iban } = zeige();
        await userEvent.type(iban(), 'DE0212');
        expect(screen.queryByText(/hat 22 Zeichen/)).not.toBeInTheDocument();
        await userEvent.tab();
        expect(screen.getByText('Eine IBAN aus Deutschland hat 22 Zeichen, hier sind es 6.')).toBeInTheDocument();
    });

    it('speichert die Angaben samt Standard', async () => {
        const { iban, onSpeichern, onSchliessen } = zeige();
        await userEvent.type(iban(), 'DE02 1203 0000 0000 2020 51');
        await userEvent.type(screen.getByRole('textbox', { name: 'BIC' }), 'byladem1001');
        await userEvent.type(screen.getByRole('textbox', { name: 'Kontoinhaber' }), 'Musterstahl GmbH');
        await userEvent.click(screen.getByRole('checkbox', { name: /Standard für Überweisungen/ }));
        await userEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(onSpeichern).toHaveBeenCalledWith({
            iban: 'DE02 1203 0000 0000 2020 51', bic: 'BYLADEM1001', kontoinhaber: 'Musterstahl GmbH', bankName: '', standard: true,
        });
        expect(onSchliessen).toHaveBeenCalled();
    });

    it('sagt ohne Recht, dass die neue Verbindung unbestätigt bleibt', () => {
        zeige(null, false);
        expect(screen.getByText(/wird deshalb als „nicht bestätigt“ gespeichert/)).toBeInTheDocument();
    });

    it('lässt den Standard nur mit Recht festlegen und nennt sonst den Grund', () => {
        zeige(null, false);
        expect(screen.getByRole('checkbox', { name: /Standard für Überweisungen/ })).toBeDisabled();
        expect(screen.getByText('Den Standard legen alle fest, die Rechnungen genehmigen dürfen.')).toBeInTheDocument();
    });

    it('warnt ohne Recht, dass eine Änderung an einer bestätigten Verbindung die Bestätigung aufhebt', async () => {
        const bestaetigt: LieferantBankverbindung = {
            id: 1, iban: 'DE02120300000000202051', bic: null, kontoinhaber: 'Muster GmbH', bankName: null,
            bestaetigt: true, bestaetigtAm: '2026-12-01T08:00:00', bestaetigtVon: 'Max Mustermann', zuletztGesehenAm: null,
            quelle: 'HAND', aktiv: true, standard: false, erstelltAm: '2026-12-01T08:00:00',
        };
        zeige(bestaetigt, false);
        expect(screen.queryByText(/wieder nicht bestätigt/)).not.toBeInTheDocument();
        await userEvent.type(screen.getByRole('textbox', { name: 'BIC' }), 'BYLADEM1001');
        expect(screen.getByText('Danach ist die Bankverbindung wieder nicht bestätigt und kommt erst nach erneuter Bestätigung in Überweisungen.')).toBeInTheDocument();
    });
});
