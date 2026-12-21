import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { SchrittStunden } from './SchrittStunden';
import { testErgebnis } from './stundensatzTestdaten';
import type { StundenZeile, StundensatzErgebnis } from './stundensatzTypen';
import type { useEinstellungen } from './useEinstellungen';

function zeichne(ergebnis: StundensatzErgebnis, uebernimm = vi.fn().mockResolvedValue(true)) {
    const einstellungen = { entwuerfe: { interne: '5', gewinn: '20', wagnis: '3', aufschlaege: {} }, uebernimm } as ReturnType<typeof useEinstellungen>;
    render(<MemoryRouter><ToastProvider><SchrittStunden ergebnis={ergebnis} einstellungen={einstellungen} /></ToastProvider></MemoryRouter>);
    return uebernimm;
}

const mitTagen = (tage: number[]) => testErgebnis({
    stundenzeilen: tage.map((t, i) => ({ ...testErgebnis().stundenzeilen[0], mitarbeiterId: i + 1, name: `Max Mustermann ${i + 1}`, ausgeklammerteTage: t })),
});

afterEach(() => vi.restoreAllMocks());

const chef = (teil: Partial<StundenZeile>): StundenZeile => ({
    ...testErgebnis().stundenzeilen[0], mitarbeiterId: 4, name: 'Erika Musterfrau', istGeschaeftsfuehrer: true, ...teil,
});

describe('SchrittStunden', () => {
    it('übernimmt die internen Stunden erst beim Abschluss der Eingabe', async () => {
        const uebernimm = zeichne(testErgebnis());
        const feld = screen.getByRole('textbox', { name: 'Interne Stunden in Prozent' });
        await userEvent.clear(feld);
        await userEvent.type(feld, '7,5');
        expect(uebernimm).not.toHaveBeenCalled();
        await userEvent.keyboard('{Enter}');
        expect(uebernimm).toHaveBeenCalledWith({ interne: '7,5' });
        expect(screen.getByRole('button', { name: 'Mehr zu: Interne Stunden' })).toBeVisible();
    });

    it('markiert geschätzte Werte', () => {
        zeichne(testErgebnis());
        expect(screen.getByText('Mit ≈ markierte Werte sind geschätzt, bitte prüfen.')).toBeVisible();
        expect(screen.getAllByText('(geschätzt)')).toHaveLength(1);
    });

    it('zeigt ohne Langzeitkrankmeldung keine Spalte für herausgerechnete Tage', () => {
        zeichne(mitTagen([0]));
        expect(screen.queryByText('Krankengeld/Wiedereingliederung')).toBeNull();
    });

    it('nennt herausgerechnete Tage mit richtiger Einzahl und Mehrzahl', () => {
        zeichne(mitTagen([1, 0]));
        expect(screen.getByText('Krankengeld/Wiedereingliederung')).toBeVisible();
        expect(screen.getByText(/Bei 1 Mitarbeiter sind .* zusammen 1 Tag\./)).toBeVisible();
    });

    it('zeigt Büro-Kräfte ohne verkaufbare Stunden', () => {
        const zeile = { ...testErgebnis().stundenzeilen[0], mitarbeiterId: 9, name: 'Erika Musterfrau', keineVerkaufbarenStunden: true, verkaeuflicheStunden: 0 };
        zeichne(testErgebnis({ stundenzeilen: [testErgebnis().stundenzeilen[0], zeile] }));
        const reihe = screen.getByRole('row', { name: /Erika Musterfrau/ });
        expect(reihe).toHaveTextContent('Büro, keine verkaufbaren Stunden');
        expect(reihe).toHaveTextContent(/0\sStd\.$/);
        expect(screen.getByRole('row', { name: /Max Mustermann/ })).not.toHaveTextContent('Büro');
    });

    it('zählt mehrere Mitarbeiter zusammen', () => {
        zeichne(mitTagen([100, 22]));
        expect(screen.getByText(/Bei 2 Mitarbeitern sind .* zusammen 122 Tage\./)).toBeVisible();
    });

    describe('produktive Stunden des Geschäftsführers', () => {
        it('nennt die Wochenangabe als Quelle der Stunden', () => {
            zeichne(testErgebnis({ stundenzeilen: [chef({ produktiveStundenProWoche: 30, stundenAusWochenangabe: true, sollIstDefault: false })] }));
            const reihe = screen.getByRole('row', { name: /Erika Musterfrau/ });
            expect(reihe).toHaveTextContent('aus deiner Angabe: 30 Std./Woche');
            expect(screen.getByRole('button', { name: 'Mehr zu: Produktive Stunden pro Woche' })).toBeVisible();
            expect(screen.queryByText(/fehlt noch/)).toBeNull();
        });

        it('zeigt eine Angabe, die hinter den Zeitbuchungen zurücksteht', () => {
            zeichne(testErgebnis({ modus: 'RUECKWIRKEND', stundenzeilen: [chef({ produktiveStundenProWoche: 30, stundenAusWochenangabe: false })] }));
            expect(screen.getByRole('row', { name: /Erika Musterfrau/ })).toHaveTextContent('Deine Angabe: 30 Std./Woche, gezählt werden die Zeitbuchungen');
        });

        it('weist amber auf eine fehlende Angabe hin und führt zum Mitarbeiter-Editor', () => {
            zeichne(testErgebnis({ stundenzeilen: [chef({ produktiveStundenProWoche: null, stundenAusWochenangabe: false, sollIstDefault: true })] }));
            const reihe = screen.getByRole('row', { name: /Erika Musterfrau/ });
            expect(reihe).toHaveTextContent('Produktive Stunden pro Woche fehlt noch, gerechnet mit 8 Std. pro Werktag.');
            expect(screen.getByRole('link', { name: 'Stunden pro Woche angeben für Erika Musterfrau' }))
                .toHaveAttribute('href', '/mitarbeiter?mitarbeiterId=4&feld=produktive-stunden');
        });

        it('zeigt bei Büro-Geschäftsführern und anderen Mitarbeitern nichts davon', () => {
            zeichne(testErgebnis({ stundenzeilen: [
                chef({ keineVerkaufbarenStunden: true, produktiveStundenProWoche: null }),
                { ...testErgebnis().stundenzeilen[0], produktiveStundenProWoche: null, stundenAusWochenangabe: false },
            ] }));
            expect(screen.queryByText(/Std\.\/Woche|fehlt noch/)).toBeNull();
            expect(screen.queryByRole('link')).toBeNull();
        });
    });

    describe('Herkunft der internen Stunden', () => {
        const zeile = (teil: Partial<StundenZeile>) => testErgebnis({ stundenzeilen: [{ ...testErgebnis().stundenzeilen[0], ...teil }] });
        const zelle = () => screen.getByRole('cell', { name: /104/ });

        it('nennt den eigenen Anteil aus den Zeitbuchungen, ohne Schätz-Markierung', () => {
            zeichne(zeile({ interneQuelle: 'ZEITBUCHUNGEN', interneAnteilProzent: 62.4, interneIstDefault: false, krankheitIstDefault: false }));
            expect(zelle()).toHaveTextContent('aus Zeitbuchungen: 62,4 %');
            expect(zelle()).not.toHaveTextContent('≈');
            expect(screen.queryByText('(geschätzt)')).toBeNull();
        });

        it('markiert die eingestellte Quote als geschätzt und nennt sie', () => {
            zeichne(zeile({ interneQuelle: 'STANDARD', interneAnteilProzent: 5, interneIstDefault: true, krankheitIstDefault: false }));
            expect(zelle()).toHaveTextContent('≈');
            expect(zelle()).toHaveTextContent('Standard 5 %');
            expect(within(zelle()).getByText('(geschätzt)')).toBeInTheDocument();
        });

        it('zeigt ohne interne Stunden keine Herkunft', () => {
            zeichne(zeile({ interneQuelle: 'KEINE', interneAnteilProzent: 0, interneStunden: 0, interneIstDefault: false }));
            const reihe = screen.getByRole('row', { name: /Max Mustermann/ });
            expect(reihe).not.toHaveTextContent('aus Zeitbuchungen');
            expect(reihe).not.toHaveTextContent('Standard');
        });

        it('sagt unter dem Prozentfeld, dass es nur ohne genug Zeitbuchungen gilt', () => {
            zeichne(testErgebnis());
            expect(screen.getByText('Gilt nur für Mitarbeiter ohne genug Zeitbuchungen. Wer schon bucht, bekommt seinen eigenen Anteil.')).toBeVisible();
        });
    });
});
