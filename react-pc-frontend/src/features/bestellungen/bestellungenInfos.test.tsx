import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { AblegenInfo, GutschriftZuordnenInfo, LieferterminInfo, NeueVersionInfo, VergangeneInfo } from './bestellungenInfos';

describe('Erklärungen der Bestellungen-Seite', () => {
    it('„Vergangene“: bezahlt allein reicht nicht', async () => {
        render(<VergangeneInfo />);
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Vergangene' }));
        expect(await screen.findByText(/Eine bezahlte Rechnung oder eine Gutschrift ohne Zuordnung bleibt vorne stehen\./)).toBeInTheDocument();
    });

    it('„Liefertermin“: woher er kommt und welche Auftragsbestätigung gilt', async () => {
        render(<LieferterminInfo />);
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Liefertermin' }));
        expect(await screen.findByText(/nur eine Kalenderwoche, zeigt das Programm den Montag dieser Woche/)).toBeInTheDocument();
        expect(screen.getByText(/erst ab Samstag als überfällig/)).toBeInTheDocument();
        expect(screen.getByText(/geänderte Auftragsbestätigung mit derselben Nummer, gilt von selbst die neueste\. Die andere heißt „Alte Version“\./)).toBeInTheDocument();
        expect(screen.getByText(/Hat die neue eine andere Nummer, fragt das Programm dich\. Bis du antwortest, zählen beide\./)).toBeInTheDocument();
    });

    it('„Neue Version“: was Ja, Nein und keine Antwort bewirken', async () => {
        render(<NeueVersionInfo />);
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Neue Version' }));
        expect(await screen.findByText(/Bei „Ja“ zählen Betrag und Liefertermin nur noch aus der neuen .* Bei „Nein“ gelten beide.* Solange du nicht antwortest, ändert sich nichts\./)).toBeInTheDocument();
    });

    it('„Gutschrift zuordnen“: Kosten sinken erst mit der Zuordnung, Zahlungen bleiben', async () => {
        render(<GutschriftZuordnenInfo />);
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Gutschrift zuordnen' }));
        expect(await screen.findByText(/Erst wenn du zuordnest, sinken die Kosten .* Zahlungen ändern sich nicht\./)).toBeInTheDocument();
    });

    it('„Ablegen“: eine neue Rechnung holt die Bestellung von selbst nach vorne', async () => {
        render(<AblegenInfo />);
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Ablegen' }));
        expect(await screen.findByText(/Kommt eine neue Rechnung dazu, steht die Bestellung von selbst wieder vorne\./)).toBeInTheDocument();
    });
});
