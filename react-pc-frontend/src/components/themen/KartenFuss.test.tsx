import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { KartenFuss } from './KartenFuss';
import { ThemenKarte } from './ThemenKarte';

describe('KartenFuss', () => {
    it('sagt ohne Änderung „Alles gespeichert“ und sperrt Speichern mit Grund', () => {
        render(<KartenFuss geaendert={false} speichert={false} onSpeichern={vi.fn()} />);
        expect(screen.getByRole('status')).toHaveTextContent('Alles gespeichert');
        const knopf = screen.getByRole('button', { name: 'Speichern' });
        expect(knopf).toBeDisabled();
        expect(knopf).toHaveAttribute('title', 'Du hast noch nichts geändert.');
    });

    it('meldet ungespeicherte Änderungen und speichert', async () => {
        const onSpeichern = vi.fn();
        render(<KartenFuss geaendert speichert={false} onSpeichern={onSpeichern} />);
        expect(screen.getByRole('status')).toHaveTextContent('Ungespeicherte Änderungen');
        await userEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(onSpeichern).toHaveBeenCalledTimes(1);
    });

    it('nennt den Grund, wenn trotz Änderung nicht gespeichert werden kann', () => {
        render(<KartenFuss geaendert speichert={false} onSpeichern={vi.fn()} gesperrt="Die Adresse fehlt." />);
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
        expect(screen.getByRole('status')).toHaveTextContent('Die Adresse fehlt.');
    });

    it('sperrt während des Speicherns', () => {
        render(<KartenFuss geaendert speichert onSpeichern={vi.fn()} />);
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
        expect(screen.getByRole('status')).toHaveTextContent('Wird gespeichert');
    });

    it('lässt sich auch ohne Änderung speichern, wenn die Vorgabe erst bestätigt werden muss', () => {
        render(<KartenFuss geaendert={false} speichert={false} onSpeichern={vi.fn()} status="Noch nicht festgelegt" speicherbar />);
        expect(screen.getByRole('status')).toHaveTextContent('Noch nicht festgelegt');
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeEnabled();
    });
});

describe('ThemenKarte', () => {
    it('zeigt Titel, Info, Satz, Aktion, Inhalt und Fuß', () => {
        render(
            <ThemenKarte titel="Resturlaub" info={<button>Info</button>} satz="Kurzer Satz." aktion={<button>Neues Postfach</button>}
                fuss={<KartenFuss geaendert={false} speichert={false} onSpeichern={vi.fn()} />}>
                <p>Felder</p>
            </ThemenKarte>,
        );
        expect(screen.getByRole('heading', { name: 'Resturlaub', level: 3 })).toBeInTheDocument();
        for (const text of ['Info', 'Kurzer Satz.', 'Neues Postfach', 'Felder', 'Alles gespeichert']) {
            expect(screen.getByText(text)).toBeInTheDocument();
        }
    });
});
