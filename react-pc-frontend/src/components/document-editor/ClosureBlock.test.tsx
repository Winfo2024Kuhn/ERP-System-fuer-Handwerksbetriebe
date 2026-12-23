/**
 * Vitest-Suite fuer ClosureBlock – Schwerpunkt: Ausweis des Pauschalrabatts.
 *
 * Hintergrund (Regressions-Bug, 2026-08-28): Der Dokument-Pauschalrabatt lag nur
 * als Metadatum in positionenJson. Der Abschluss zeigte deshalb die Summe VOR
 * Rabatt, waehrend Rechnung und PDF den rabattierten Betrag auswiesen. Der
 * Abschluss muss den Betrag zeigen, der auch berechnet und versendet wird.
 *
 * DSGVO: ausschliesslich Dummy-Daten.
 */
import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import type { ComponentProps } from 'react';
import { ClosureBlock as EchterClosureBlock } from './ClosureBlock';
import { BAULEISTUNG, KLEINUNTERNEHMER, REGEL } from './steuer/steuerTestHilfe';
import type { ClosureSummary } from './helpers';

/** Mit 19 % Umsatzsteuer, wenn der Test nichts anderes sagt. */
const ClosureBlock = (props: Omit<ComponentProps<typeof EchterClosureBlock>, 'steuer'> & Partial<Pick<ComponentProps<typeof EchterClosureBlock>, 'steuer'>>) =>
    <EchterClosureBlock steuer={REGEL} {...props} />;

const summary: ClosureSummary = {
    sections: [],
    sonstigeTotal: 3412.2,
    hasSonstige: false,
    gesamtNetto: 3412.2,
};

const summaryMitAbschnitten: ClosureSummary = {
    sections: [{ label: 'Stahlbau', total: 1000, position: '1' }],
    sonstigeTotal: 0,
    hasSonstige: false,
    gesamtNetto: 1000,
};

describe('ClosureBlock – Pauschalrabatt', () => {
    it('weist Zwischensumme, Rabattzeile und Endsumme aus', () => {
        render(<ClosureBlock summary={summary} globalRabatt={3} />);

        expect(screen.getByText('Zwischensumme Netto')).toBeInTheDocument();
        expect(screen.getByText(/Rabatt 3,00 %/)).toBeInTheDocument();
        expect(screen.getByText('Gesamtsumme Netto nach Rabatt')).toBeInTheDocument();
        // 3412,20 − 3% = 3309,83
        expect(screen.getByText(/3\.309,83/)).toBeInTheDocument();
        expect(screen.getByText(/−\s*102,37/)).toBeInTheDocument();
    });

    it('zeigt ohne Rabatt weiterhin nur die schlichte Gesamtsumme', () => {
        render(<ClosureBlock summary={summary} />);

        expect(screen.getByText('Gesamtsumme Netto')).toBeInTheDocument();
        expect(screen.queryByText('Zwischensumme Netto')).not.toBeInTheDocument();
        expect(screen.queryByText(/^Rabatt /)).not.toBeInTheDocument();
        expect(screen.getByText(/3\.412,20/)).toBeInTheDocument();
    });

    it('weist den Rabatt auch bei aufgegliederten Bauabschnitten aus', () => {
        render(<ClosureBlock summary={summaryMitAbschnitten} globalRabatt={10} />);

        expect(screen.getByText('Stahlbau')).toBeInTheDocument();
        expect(screen.getByText('Gesamtsumme Netto nach Rabatt')).toBeInTheDocument();
        expect(screen.getByText(/900,00/)).toBeInTheDocument();
    });

    it('ignoriert unplausible Rabattwerte', () => {
        // Negativ = kein Rabatt: die Zeile darf nicht auftauchen.
        render(<ClosureBlock summary={summary} globalRabatt={-5} />);

        expect(screen.getByText('Gesamtsumme Netto')).toBeInTheDocument();
        expect(screen.queryByText('Zwischensumme Netto')).not.toBeInTheDocument();
    });

    it('blendet den Rabatt bei leerem Dokument nicht ein', () => {
        const leer: ClosureSummary = { sections: [], sonstigeTotal: 0, hasSonstige: false, gesamtNetto: 0 };
        render(<ClosureBlock summary={leer} globalRabatt={5} />);

        expect(screen.getByText('Keine Leistungen vorhanden')).toBeInTheDocument();
        expect(screen.queryByText('Zwischensumme Netto')).not.toBeInTheDocument();
    });
});

/**
 * Der Abrechnungsstand einer Schlussrechnung im Editor.
 *
 * Kern der Regel: Eine Schlussrechnung rechnet die Leistungen ab, die
 * tatsaechlich in ihr stehen — nicht den rechnerischen Rest zur Auftragssumme.
 * Der Unterschied zur Auftragsbestaetigung steht als eigene Zeile darunter, und
 * der Auftrag gilt danach per Definition als zu 100 % abgerechnet.
 */
describe('ClosureBlock – Abrechnungsstand der Schlussrechnung', () => {
    /** Positionssumme der aktuellen Rechnung, ohne Bauabschnitte. */
    const summaryFuer = (gesamtNetto: number): ClosureSummary => ({
        gesamtNetto,
        sections: [],
        sonstigeTotal: gesamtNetto,
        hasSonstige: true,
    });

    /**
     * Auftrag über 10.000 € netto, davon 4.000 € als Teilrechnung gestellt.
     * `positionenNetto` ist die Summe der Positionen, die in der Schlussrechnung
     * stehen geblieben sind.
     */
    const schlussrechnung = (positionenNetto: number, extra = {}) => (
        <ClosureBlock
            summary={summaryFuer(positionenNetto)}
            dokumentTyp="SCHLUSSRECHNUNG"
            bereitsAbgerechnetDurchAndere={4000}
            basisdokumentBetragNetto={10000}
            {...extra}
        />
    );

    it('fordert nur die tatsaechlich enthaltenen Leistungen abzueglich der Teilrechnung', () => {
        // 8.000 € angefallen (Gerüst entfiel), 4.000 € gestellt -> 4.000 € netto offen.
        render(schlussrechnung(8000));

        // Steht mehrfach da: einmal als "diese Schlussrechnung", einmal als Zahlbetrag.
        expect(screen.getAllByText(/netto 4\.000,00 €/).length).toBeGreaterThan(0);
        // Der alte Rechenweg (10.000 - 4.000) haette 6.000 € gefordert.
        expect(screen.queryByText(/netto 6\.000,00 €/)).toBeNull();
    });

    it('weist die entfallene Differenz als eigene Zeile mit Leistungsnamen aus', () => {
        render(schlussrechnung(8000, { differenzHinweis: 'Gerüststellung' }));

        expect(screen.getByText('Nicht angefallen')).toBeTruthy();
        expect(screen.getByText('Gerüststellung')).toBeTruthy();
    });

    it('weist unvorhergesehene Zusatzleistungen als Zuschlag aus', () => {
        // 11.000 € geleistet bei 10.000 € Auftrag.
        render(schlussrechnung(11000, { differenzHinweis: 'Kernbohrung Kellerwand' }));

        expect(screen.getByText('Zusätzliche Leistungen')).toBeTruthy();
        expect(screen.getByText('Kernbohrung Kellerwand')).toBeTruthy();
    });

    it('erklaert die Differenzzeile auch ohne aufloesbaren Positionsvergleich', () => {
        render(schlussrechnung(8000));

        expect(screen.getByText('Nicht angefallen')).toBeTruthy();
        expect(screen.getByText('Unterschied zur Auftragsbestätigung')).toBeTruthy();
    });

    it('zeigt ohne Abweichung gar keine Differenzzeile', () => {
        render(schlussrechnung(10000));

        expect(screen.queryByText('Nicht angefallen')).toBeNull();
        expect(screen.queryByText('Zusätzliche Leistungen')).toBeNull();
    });

    it('meldet den Auftrag als zu 100 % abgerechnet, auch wenn weniger berechnet wurde', () => {
        render(schlussrechnung(8000));

        expect(screen.getByText(/sind 100 % des Auftrags abgerechnet/)).toBeTruthy();
    });

    it('laesst nach der Schlussrechnung nichts offen', () => {
        render(schlussrechnung(8000));

        expect(screen.getByText('Noch offen nach dieser Rechnung')).toBeTruthy();
        expect(screen.getByText(/netto 0,00 €/)).toBeTruthy();
    });

    it('rechnet bei einer Teilrechnung weiterhin anteilig', () => {
        // Gegenprobe: nur die Schlussrechnung bekommt die 100-%-Regel.
        render(
            <ClosureBlock
                summary={summaryFuer(2500)}
                dokumentTyp="TEILRECHNUNG"
                bereitsAbgerechnetDurchAndere={0}
                basisdokumentBetragNetto={10000}
            />
        );

        expect(screen.getByText(/sind 25 % des Auftrags abgerechnet/)).toBeTruthy();
    });

    describe('Fortschrittsbalken auf der Rechnung', () => {
        it('ist standardmaessig sichtbar', () => {
            render(schlussrechnung(8000));

            expect(screen.getByText(/% des Auftrags abgerechnet/)).toBeTruthy();
        });

        it('verschwindet, wenn er abgeschaltet ist', () => {
            render(schlussrechnung(8000, { balkenAnzeigen: false }));

            expect(screen.queryByText(/% des Auftrags abgerechnet/)).toBeNull();
        });

        it('laesst die Pflichtangaben stehen, wenn er abgeschaltet ist', () => {
            // §14 Abs. 5 UStG verlangt den Ausweis der bereits abgerechneten Betraege.
            render(schlussrechnung(8000, { balkenAnzeigen: false, differenzHinweis: 'Gerüststellung' }));

            expect(screen.getByText('Auftragssumme')).toBeTruthy();
            expect(screen.getByText('Nicht angefallen')).toBeTruthy();
            expect(screen.getByText('Noch offen nach dieser Rechnung')).toBeTruthy();
        });

        it('bietet ohne Umschalt-Callback kein Bedienelement an (gesperrte Rechnung)', () => {
            render(schlussrechnung(8000));

            expect(screen.queryByRole('checkbox')).toBeNull();
        });

        it('meldet das Umschalten an den Editor, damit es gespeichert wird', () => {
            const onBalkenAnzeigenChange = vi.fn();
            render(schlussrechnung(8000, { onBalkenAnzeigenChange }));

            fireEvent.click(screen.getByRole('checkbox'));

            expect(onBalkenAnzeigenChange).toHaveBeenCalledWith(false);
        });
    });
});

/**
 * Einfache Rechnung, die den ganzen Auftrag abrechnet, und eigene Texte bzw.
 * ausgeblendete Zeilen im Abrechnungsstand (Nutzerwunsch 11/2026).
 */
describe('ClosureBlock – einfache Rechnung und eigene Zeilen', () => {
    const summaryFuer = (gesamtNetto: number): ClosureSummary => ({
        gesamtNetto, sections: [], sonstigeTotal: gesamtNetto, hasSonstige: true,
    });
    // Auftrag 5.404,00 netto, Rechnung 6.479,75 netto.
    const einfache = (extra = {}) => (
        <ClosureBlock
            summary={summaryFuer(6479.75)}
            dokumentTyp="RECHNUNG"
            basisdokumentBetragNetto={5404}
            schliesstAuftragAb
            differenzHinweis="Treppengeländer Edelstahl mit Glasfüllung"
            {...extra}
        />
    );

    it('zeigt den Abrechnungsstand wie im PDF', () => {
        render(einfache());

        expect(screen.getByText('Auftragssumme')).toBeInTheDocument();
        expect(screen.getByText(/6\.430,76 €/)).toBeInTheDocument();
        expect(screen.getByText('diese Rechnung')).toBeInTheDocument();
        expect(screen.getByText(/−\s*7\.710,90 €/)).toBeInTheDocument();
        // Wie im PDF: ganzer Auftrag ohne Vorrechnung -> keine Zeile „Noch offen“.
        expect(screen.queryByText('Noch offen nach dieser Rechnung')).toBeNull();
        expect(screen.getByText('Zusätzliche Leistungen')).toBeInTheDocument();
        expect(screen.getByText(/\+\s*1\.280,14 €/)).toBeInTheDocument();
        expect(screen.getByText('Treppengeländer Edelstahl mit Glasfüllung')).toBeInTheDocument();
        expect(screen.getByText(/sind 100 % des Auftrags abgerechnet/)).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /Mehr zu: Abrechnungsstand/ })).toBeInTheDocument();
    });

    it('zeigt bei der Abschlagsrechnung die Unterzeile wie im PDF', () => {
        render(
            <ClosureBlock
                summary={summaryFuer(5000)}
                dokumentTyp="ABSCHLAGSRECHNUNG"
                abschlagBetragNetto={1500}
                basisdokumentBetragNetto={5000}
                abschlagInfo={{ modus: 'brutto', eingabeWert: 1785 }}
            />
        );

        expect(screen.getByText('diese Abschlagsrechnung')).toBeInTheDocument();
        expect(screen.getByText('Eingabe: 1.785,00 € brutto')).toBeInTheDocument();
    });

    it('zeigt keinen Abrechnungsstand, wenn die einfache Rechnung den Auftrag nicht abschliesst', () => {
        render(einfache({ schliesstAuftragAb: false }));

        expect(screen.queryByText('Auftragssumme')).toBeNull();
        expect(screen.getByText('Gesamtsumme Netto')).toBeInTheDocument();
    });

    it('bietet gesperrt keine Knoepfe an', () => {
        render(einfache({ abschlussZeilen: { dieseRechnung: { bezeichnung: 'Rechnung Treppengeländer' } } }));

        expect(screen.getByText('Rechnung Treppengeländer')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Text ändern' })).toBeNull();
        expect(screen.queryByRole('button', { name: 'Zeile von der Rechnung entfernen' })).toBeNull();
    });

    it('meldet das Ausblenden der Differenzzeile an den Editor', () => {
        const onAbschlussZeileAendern = vi.fn();
        render(einfache({ onAbschlussZeileAendern }));

        const knoepfe = screen.getAllByRole('button', { name: 'Zeile von der Rechnung entfernen' });
        expect(knoepfe).toHaveLength(2);
        fireEvent.click(knoepfe[1]);

        expect(onAbschlussZeileAendern).toHaveBeenCalledWith('differenz', { ausgeblendet: true });
    });

    it('laesst Zahlbetrag und Rest gleich, wenn Zeilen ausgeblendet sind', () => {
        render(einfache({
            onAbschlussZeileAendern: vi.fn(),
            abschlussZeilen: { dieseRechnung: { ausgeblendet: true }, differenz: { ausgeblendet: true } },
        }));

        expect(screen.getAllByText('Steht nicht auf der Rechnung')).toHaveLength(2);
        expect(screen.getAllByRole('button', { name: 'Wieder einblenden' })).toHaveLength(2);
        expect(screen.getByText('Zahlbetrag')).toBeInTheDocument();
        expect(screen.getAllByText(/7\.710,90 €/).length).toBeGreaterThanOrEqual(2);
        expect(screen.getByText(/\+\s*1\.280,14 €/)).toBeInTheDocument();
    });
});

/** § 19 UStG: keine Steuerzeile, kein „netto“/„brutto“, darunter der Satz vom Dokument. */
describe('ClosureBlock – Kleinunternehmer', () => {
    const summaryFuer = (gesamtNetto: number): ClosureSummary => ({
        gesamtNetto, sections: [], sonstigeTotal: gesamtNetto, hasSonstige: true,
    });
    const HINWEIS = 'Steuerfrei als Kleinunternehmer nach § 19 UStG.';

    it('3.200 € bleiben 3.200 €, mit dem Hinweis unter der Summe', () => {
        render(<ClosureBlock steuer={KLEINUNTERNEHMER} summary={summaryFuer(3200)} dokumentTyp="ANGEBOT" />);

        expect(screen.getByText('Gesamtsumme')).toBeInTheDocument();
        expect(screen.getByText('3.200,00 €')).toBeInTheDocument();
        expect(screen.getByText(HINWEIS)).toBeInTheDocument();
        expect(screen.queryByText(/netto|brutto|USt\b(?!G)/i)).not.toBeInTheDocument();
    });

    it('nennt mit Rabatt Zwischensumme, Rabatt und Gesamtsumme nach Rabatt ohne „Netto“', () => {
        render(<ClosureBlock steuer={KLEINUNTERNEHMER} summary={summaryFuer(1000)} globalRabatt={10} />);

        expect(screen.getByText('Zwischensumme')).toBeInTheDocument();
        expect(screen.getByText('Gesamtsumme nach Rabatt')).toBeInTheDocument();
        expect(screen.getByText('900,00 €')).toBeInTheDocument();
        expect(screen.queryByText(/netto/i)).not.toBeInTheDocument();
    });

    it('Schlussrechnung mit Vorrechnung: jede Zeile nur mit einem Betrag, Hinweis einmal unter dem Zahlbetrag', () => {
        render(
            <ClosureBlock
                steuer={KLEINUNTERNEHMER}
                summary={summaryFuer(3200)}
                dokumentTyp="SCHLUSSRECHNUNG"
                basisdokumentBetragNetto={3200}
                bereitsAbgerechnetDurchAndere={1000}
                abrechnungsPositionen={[{ dokumentNummer: 'RE-2026-0001', typ: 'ABSCHLAGSRECHNUNG', datum: '2026-10-01', betragNetto: 1000, abschlagsNummer: 1 }]}
            />
        );

        expect(screen.getByText('− 1.000,00 €')).toBeInTheDocument();
        expect(screen.getByText('− 2.200,00 €')).toBeInTheDocument();
        expect(screen.getByText('Zahlbetrag').parentElement!.parentElement).toHaveTextContent('2.200,00 €');
        expect(screen.getAllByText(HINWEIS)).toHaveLength(1);
        expect(screen.queryByText(/netto|brutto|USt\b(?!G)/i)).not.toBeInTheDocument();
    });

    it('§ 13b: ein Betrag, Pflichtsatz unter der Summe, darunter der Schalter', () => {
        render(<ClosureBlock steuer={BAULEISTUNG} summary={summaryFuer(1000)} steuerSchalter={<button type="button">Schalter</button>} />);

        expect(screen.getAllByText('1.000,00 €')).toHaveLength(1);
        const satz = screen.getByText('Steuerschuldnerschaft des Leistungsempfängers (§ 13b UStG).');
        expect(satz.compareDocumentPosition(screen.getByRole('button', { name: 'Schalter' })) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        expect(screen.queryByText(/netto|brutto|19 %/i)).not.toBeInTheDocument();
    });

    it('zeigt keine Summe, solange die Steuerart nicht feststeht', () => {
        render(<ClosureBlock steuer={null} summary={summaryFuer(3200)} dokumentTyp="SCHLUSSRECHNUNG" basisdokumentBetragNetto={3200} />);

        expect(screen.getByText('Die Summe erscheint, sobald die Umsatzsteuer geladen ist.')).toBeInTheDocument();
        expect(screen.queryByText(/Gesamtsumme|Zahlbetrag/)).not.toBeInTheDocument();
    });
});
