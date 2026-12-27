import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { AnsprechpartnerDialog } from './AnsprechpartnerDialog';
import { LIEFERANT_BEREICH } from './ansprechpartnerBereich';
import type { Ansprechpartner } from './ansprechpartnerEntwurf';

/** Dummy-Daten (DSGVO): Max Mustermann. */
const MAX: Ansprechpartner = {
    id: 1, anrede: 'HERR', vorname: 'Max', nachname: 'Mustermann', aufgabe: 'Außendienst',
    telefon: null, mobiltelefon: '0171 1234567', email: 'max@muster.de', notiz: null,
};

function rendern(props: Partial<Parameters<typeof AnsprechpartnerDialog>[0]> = {}) {
    const onSpeichern = vi.fn().mockResolvedValue(true);
    const onSchliessen = vi.fn();
    render(
        <AnsprechpartnerDialog
            offen
            ansprechpartner={null}
            speichert={false}
            emailHinweis={LIEFERANT_BEREICH.emailHinweis}
            onSpeichern={onSpeichern}
            onSchliessen={onSchliessen}
            {...props}
        />
    );
    return { onSpeichern, onSchliessen };
}

describe('AnsprechpartnerDialog', () => {
    it('zeigt alle Felder in Ausfüllreihenfolge und markiert den Nachnamen als Pflicht', () => {
        rendern();
        const dialog = screen.getByRole('dialog', { name: 'Ansprechpartner hinzufügen' });
        const d = within(dialog);
        const felder = ['Anrede', 'Vorname', 'Nachname *', 'Aufgabe', 'Telefon', 'Handy', 'E-Mail', 'Geburtstag', 'Notiz'].map(name => d.getByLabelText(name));
        for (let i = 1; i < felder.length; i++) {
            // Jedes Feld steht im DOM hinter dem vorigen.
            expect(felder[i - 1].compareDocumentPosition(felder[i]) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        }
        expect(d.getByLabelText('Nachname *')).toBeRequired();
        expect(d.getByLabelText('Aufgabe')).toHaveAttribute('placeholder', 'z. B. Außendienst, Innendienst, Buchhaltung');
        expect(d.getByLabelText('Nachname *')).toHaveAttribute('maxLength', '255');
    });

    it('zeigt einen gespeicherten Geburtstag und reicht ihn beim Speichern weiter', async () => {
        const user = userEvent.setup();
        const { onSpeichern } = rendern({ ansprechpartner: { ...MAX, geburtstag: '1980-05-01' } });
        expect(screen.getByLabelText('Geburtstag')).toHaveTextContent('01.05.1980');
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(onSpeichern).toHaveBeenCalledWith(expect.objectContaining({ geburtstag: '1980-05-01' }));
    });

    it('sperrt Speichern mit sichtbarem Grund, bis ein Nachname da ist', async () => {
        const user = userEvent.setup();
        const { onSpeichern, onSchliessen } = rendern();
        const speichern = screen.getByRole('button', { name: 'Speichern' });
        expect(speichern).toBeDisabled();
        expect(speichern).toHaveAccessibleDescription('Bitte einen Nachnamen eintragen.');

        await user.type(screen.getByLabelText('Nachname *'), 'Mustermann');
        expect(speichern).toBeEnabled();
        await user.click(speichern);

        expect(onSpeichern).toHaveBeenCalledWith(expect.objectContaining({ nachname: 'Mustermann', email: '' }));
        expect(onSchliessen).toHaveBeenCalled();
    });

    it('prüft das E-Mail-Format vor dem Speichern und erklärt es am Feld', async () => {
        const user = userEvent.setup();
        rendern();
        await user.type(screen.getByLabelText('Nachname *'), 'Mustermann');
        const email = screen.getByLabelText('E-Mail');
        await user.type(email, 'max@muster');
        await user.tab();

        const meldung = 'Die E-Mail-Adresse sieht nicht richtig aus (Beispiel: name@firma.de).';
        expect(email).toHaveAttribute('aria-invalid', 'true');
        expect(email).toHaveAccessibleDescription(meldung);
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();

        await user.type(email, '.de');
        expect(email).not.toHaveAttribute('aria-invalid');
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeEnabled();
    });

    it('füllt beim Bearbeiten die Felder vor und bleibt bei Fehlschlag offen', async () => {
        const user = userEvent.setup();
        const onSpeichern = vi.fn().mockResolvedValue(false);
        const { onSchliessen } = rendern({ ansprechpartner: MAX, onSpeichern });
        const dialog = screen.getByRole('dialog', { name: 'Ansprechpartner bearbeiten' });
        expect(within(dialog).getByLabelText('Vorname')).toHaveValue('Max');
        expect(within(dialog).getByLabelText('Handy')).toHaveValue('0171 1234567');

        await user.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(onSpeichern).toHaveBeenCalledWith(expect.objectContaining({ anrede: 'HERR', nachname: 'Mustermann' }));
        expect(onSchliessen).not.toHaveBeenCalled();
    });

    it('sperrt während des Speicherns beide Knöpfe', () => {
        rendern({ ansprechpartner: MAX, speichert: true });
        expect(screen.getByRole('button', { name: 'Abbrechen' })).toBeDisabled();
        expect(screen.getByRole('button', { name: /Speichert/ })).toBeDisabled();
    });

    describe('E-Mail mit der Endung des Lieferanten', () => {
        const DOMAIN = 'musterstahl.example';

        it('nimmt nur den Teil vor dem @ und speichert die volle Adresse', async () => {
            const user = userEvent.setup();
            const { onSpeichern } = rendern({ emailDomains: [DOMAIN] });
            await user.type(screen.getByLabelText('Nachname *'), 'Mustermann');
            const feld = screen.getByLabelText('E-Mail');
            expect(feld).toHaveAccessibleDescription('@musterstahl.example');
            expect(screen.getByText('@musterstahl.example')).toBeVisible();

            await user.type(feld, 'max.mustermann@');
            expect(feld).toHaveValue('max.mustermann');
            await user.click(screen.getByRole('button', { name: 'Speichern' }));
            expect(onSpeichern).toHaveBeenCalledWith(expect.objectContaining({ email: 'max.mustermann@musterstahl.example' }));
        });

        it('prüft die zusammengesetzte Adresse', async () => {
            const user = userEvent.setup();
            rendern({ emailDomains: [DOMAIN] });
            await user.type(screen.getByLabelText('Nachname *'), 'Mustermann');
            const feld = screen.getByLabelText('E-Mail');
            await user.type(feld, 'max?cc');
            await user.tab();
            expect(feld).toHaveAttribute('aria-invalid', 'true');
            expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
        });

        it('schaltet auf eine andere Adresse um und wieder zurück', async () => {
            const user = userEvent.setup();
            const { onSpeichern } = rendern({ emailDomains: [DOMAIN] });
            await user.type(screen.getByLabelText('Nachname *'), 'Mustermann');
            await user.type(screen.getByLabelText('E-Mail'), 'max');

            await user.click(screen.getByRole('button', { name: 'Andere Adresse eingeben' }));
            const frei = screen.getByLabelText('E-Mail');
            expect(frei).toHaveValue('max@musterstahl.example');
            expect(frei).toHaveFocus();
            await user.clear(frei);
            await user.type(frei, 'max@privat-muster.de');

            await user.click(screen.getByRole('button', { name: 'Adresse von musterstahl.example verwenden' }));
            expect(screen.getByLabelText('E-Mail')).toHaveValue('max');
            await user.click(screen.getByRole('button', { name: 'Speichern' }));
            expect(onSpeichern).toHaveBeenCalledWith(expect.objectContaining({ email: 'max@musterstahl.example' }));
        });

        it('wechselt beim Einfügen einer fremden Adresse ins freie Feld', async () => {
            const user = userEvent.setup();
            rendern({ emailDomains: [DOMAIN] });
            await user.click(screen.getByLabelText('E-Mail'));
            await user.paste('max@anders-muster.de');
            expect(screen.getByLabelText('E-Mail')).toHaveValue('max@anders-muster.de');
            expect(screen.getByRole('button', { name: 'Adresse von musterstahl.example verwenden' })).toBeVisible();
        });

        it('füllt beim Bearbeiten den Teil vor dem @ vor, wenn die Adresse passt', () => {
            rendern({ emailDomains: [DOMAIN], ansprechpartner: { ...MAX, email: 'max@musterstahl.example' } });
            expect(screen.getByLabelText('E-Mail')).toHaveValue('max');
        });

        it('zeigt beim Bearbeiten eine fremde Adresse vollständig im freien Feld', () => {
            rendern({ emailDomains: [DOMAIN], ansprechpartner: MAX });
            expect(screen.getByLabelText('E-Mail')).toHaveValue('max@muster.de');
            expect(screen.getByRole('button', { name: 'Adresse von musterstahl.example verwenden' })).toBeVisible();
        });

        it('bietet ohne Haupt-E-Mail nur das freie Feld mit Hinweis an', () => {
            rendern();
            expect(screen.getByLabelText('E-Mail')).toHaveAttribute('placeholder', 'name@firma.de');
            expect(screen.queryByRole('button', { name: 'Andere Adresse eingeben' })).not.toBeInTheDocument();
            expect(screen.getByText('Trag beim Lieferanten eine Haupt-E-Mail ein, dann reicht hier der Teil vor dem @.')).toBeVisible();
        });
    });

    describe('Lieferant mit mehreren Endungen', () => {
        const DOMAINS = ['musterstahl.example', 'musterstahl-handel.example'];
        const endung = () => screen.getByRole('combobox', { name: 'E-Mail-Endung' });

        it('lässt die Endung rechts auswählen, vorausgewählt ist die Haupt-Endung', async () => {
            const user = userEvent.setup();
            const { onSpeichern } = rendern({ emailDomains: DOMAINS });
            await user.type(screen.getByLabelText('Nachname *'), 'Mustermann');
            await user.type(screen.getByLabelText('E-Mail'), 'max');
            expect(endung()).toHaveTextContent('@musterstahl.example');

            await user.click(endung());
            await user.click(screen.getByRole('option', { name: '@musterstahl-handel.example' }));
            expect(endung()).toHaveTextContent('@musterstahl-handel.example');
            expect(screen.getByLabelText('E-Mail')).toHaveValue('max');
            await user.click(screen.getByRole('button', { name: 'Speichern' }));
            expect(onSpeichern).toHaveBeenCalledWith(expect.objectContaining({ email: 'max@musterstahl-handel.example' }));
        });

        it('wählt beim Bearbeiten die Endung der gespeicherten Adresse', () => {
            rendern({ emailDomains: DOMAINS, ansprechpartner: { ...MAX, email: 'max@musterstahl-handel.example' } });
            expect(screen.getByLabelText('E-Mail')).toHaveValue('max');
            expect(endung()).toHaveTextContent('@musterstahl-handel.example');
        });

        it('wählt beim Einfügen einer Adresse mit bekannter Endung diese aus', async () => {
            const user = userEvent.setup();
            rendern({ emailDomains: DOMAINS });
            await user.click(screen.getByLabelText('E-Mail'));
            await user.paste('erika@musterstahl-handel.example');
            expect(screen.getByLabelText('E-Mail')).toHaveValue('erika');
            expect(endung()).toHaveTextContent('@musterstahl-handel.example');
        });

        it('heißt der Rückweg aus dem freien Feld „Bekannte Endung verwenden“', async () => {
            const user = userEvent.setup();
            rendern({ emailDomains: DOMAINS, ansprechpartner: MAX });
            expect(screen.getByLabelText('E-Mail')).toHaveValue('max@muster.de');
            await user.click(screen.getByRole('button', { name: 'Bekannte Endung verwenden' }));
            expect(screen.getByLabelText('E-Mail')).toHaveValue('max');
            expect(endung()).toHaveTextContent('@musterstahl.example');
        });
    });
});
