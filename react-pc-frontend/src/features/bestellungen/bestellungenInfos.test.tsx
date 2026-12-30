import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { AblegenInfo, LieferterminInfo, VergangeneInfo } from './bestellungenInfos';

describe('Erklärungen der Bestellungen-Seite', () => {
    it('„Vergangene“: bezahlt allein reicht nicht', async () => {
        render(<VergangeneInfo />);
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Vergangene' }));
        expect(await screen.findByText(/Eine bezahlte Rechnung ohne Zuordnung bleibt vorne stehen\./)).toBeInTheDocument();
    });

    it('„Liefertermin“: woher er kommt, welche Auftragsbestätigung gilt und wo man ihn ändert', async () => {
        render(<LieferterminInfo />);
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Liefertermin' }));
        expect(await screen.findByText(/nur eine Kalenderwoche, zeigt das Programm den Montag dieser Woche/)).toBeInTheDocument();
        expect(screen.getByText(/beim Lieferanten im Reiter „Dokumente“/)).toBeInTheDocument();
        expect(screen.getByText(/erst ab Samstag als überfällig/)).toBeInTheDocument();
        // Eine per E-Mail geschickte neue Fassung wird heute noch übersprungen: nichts anderes versprechen
        expect(screen.getByText(/geänderte Auftragsbestätigung mit derselben Nummer, bleibt vorerst die erste stehen, auch mit dem alten Betrag\./)).toBeInTheDocument();
        expect(screen.getByText(/Liegen beide vor, gilt die neueste, die andere heißt „Alte Version“\. Mit verschiedenen Nummern zählen beide/)).toBeInTheDocument();
    });

    it('„Ablegen“: eine neue Rechnung holt die Bestellung von selbst nach vorne', async () => {
        render(<AblegenInfo />);
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Ablegen' }));
        expect(await screen.findByText(/Kommt eine neue Rechnung dazu, steht die Bestellung von selbst wieder vorne\./)).toBeInTheDocument();
    });
});
