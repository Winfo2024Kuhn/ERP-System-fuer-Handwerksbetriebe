import { useState } from 'react';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import { BestellungsAnsicht } from '../BestellungsAnsicht';
import { aktionenAttrappe, beleg, ersetztDurch } from '../ketteBeispiele.testdaten';
import type { DokumentenKette } from '../ketteTypen';
import type { BestellungAmOrt } from '../umfeld';
import type { Ansicht } from '../useAnsicht';
import { AB_ALT, AB_NEU, GUTSCHRIFT, RECHNUNG, mitFassung, mitGutschrift, option } from './vorschlaege.testdaten';

const HEUTE = new Date(2026, 9, 5);

function Huelle({ kette, ort, ansicht, aktionen, beschaeftigt }: BestellungAmOrt & { ansicht: Ansicht; aktionen: ReturnType<typeof aktionenAttrappe>; beschaeftigt: boolean }) {
    const [offen, setOffen] = useState<ReadonlySet<string>>(new Set());
    return (
        <ToastProvider>
            <BestellungsAnsicht name="Bestellungen" eintraege={[{ kette, ort }]} heute={HEUTE} aktionen={aktionen} beschaeftigt={new Set(beschaeftigt ? [kette.id] : [])}
                ansicht={ansicht} onAnsicht={() => {}} offen={offen} onAufklappen={id => setOffen(new Set([id]))} />
        </ToastProvider>
    );
}

describe.each<Ansicht>(['karten', 'liste'])('Vorschläge als %s', ansicht => {
    const zeige = (kette: DokumentenKette, ort: BestellungAmOrt['ort'], beschaeftigt = false) => {
        const aktionen = aktionenAttrappe();
        render(<Huelle kette={kette} ort={ort} ansicht={ansicht} aktionen={aktionen} beschaeftigt={beschaeftigt} />);
        return aktionen;
    };
    const klick = (name: string | RegExp) => userEvent.click(screen.getByRole('button', { name }));

    describe('neue Version einer AB', () => {
        it('fragt nach, nennt die Unterschiede und öffnet beide ABs mit einem Klick', async () => {
            const a = zeige(mitFassung, 'bestellt');
            const frage = screen.getByRole('group', { name: 'Neue Version?' });
            expect(frage).toHaveTextContent('AB 1201 ist vermutlich die neue Version von AB 1184: gleiche Artikel, 2 % günstiger.');
            expect(frage).toHaveTextContent('Gleiche Bestellnummer 4711');
            await userEvent.click(within(frage).getByRole('button', { name: 'Auftragsbestätigung 1201 öffnen' }));
            await userEvent.click(within(frage).getByRole('button', { name: 'Auftragsbestätigung 1184 öffnen' }));
            expect(a.oeffnePdf.mock.calls.map(c => c[0].id)).toEqual([2, 1]);
            expect(within(frage).getByRole('button', { name: 'Mehr zu: Neue Version' })).toBeInTheDocument();
        });
        it('Ja und Nein schicken die Antwort; der Hauptknopf bleibt daneben stehen', async () => {
            const a = zeige(mitFassung, 'bestellt');
            expect(screen.getByRole('button', { name: 'Rechnung suchen' })).toBeEnabled();
            await klick('Ja, neue Version');
            await klick('Nein, beide gelten');
            expect(a.fassungEntscheiden.mock.calls).toEqual([[mitFassung, AB_NEU, AB_ALT, 'NEUE_VERSION'], [mitFassung, AB_NEU, AB_ALT, 'BEIDE_GELTEN']]);
        });
        it('„Vergleichen“ öffnet beide nebeneinander', async () => {
            const a = zeige(mitFassung, 'bestellt');
            await klick('Vergleichen');
            expect(a.fassungVergleichen).toHaveBeenCalledWith(mitFassung, mitFassung.fassungsVorschlaege![0]);
        });
        it('mehrere Fragen kommen nacheinander; solange gespeichert wird, ist alles gesperrt', () => {
            zeige({ ...mitFassung, fassungsVorschlaege: [mitFassung.fassungsVorschlaege![0], { ...mitFassung.fassungsVorschlaege![0], alt: beleg(3, 'AUFTRAGSBESTAETIGUNG', '1100', null) }] }, 'bestellt', true);
            expect(screen.getAllByRole('group', { name: 'Neue Version?' })).toHaveLength(1);
            expect(screen.getByText('Danach kommt noch 1 Frage.')).toBeInTheDocument();
            expect(screen.getByRole('button', { name: 'Ja, neue Version' })).toBeDisabled();
        });
        it('ältere Antworten ohne die Felder zeigen nichts', () => {
            zeige({ ...mitFassung, fassungsVorschlaege: undefined, gutschriftVorschlaege: undefined }, 'bestellt');
            expect(screen.queryByRole('group', { name: 'Neue Version?' })).toBeNull();
        });
        it('„Rückgängig“ nur an einer bestätigten alten Version', async () => {
            const bestaetigt = ersetztDurch(AB_ALT, 2, true);
            const kette = { ...mitFassung, fassungsVorschlaege: [], dokumente: [bestaetigt, AB_NEU, ersetztDurch(beleg(3, 'AUFTRAGSBESTAETIGUNG', '1201', '2026-08-01'), 2)] };
            const a = zeige(kette, 'bestellt');
            await klick(/^3 Belege/);
            const knoepfe = screen.getAllByRole('button', { name: /Rückgängig/ });
            expect(knoepfe).toHaveLength(1);
            expect(knoepfe[0]).toHaveAccessibleName('Rückgängig: AB 1184 gilt wieder für sich');
            await userEvent.click(knoepfe[0]);
            expect(a.fassungRueckgaengig).toHaveBeenCalledWith(kette, bestaetigt);
        });
        it('drei Punkte: „Neue Version festlegen“ nur mit AB', async () => {
            const a = zeige({ ...mitFassung, fassungsVorschlaege: [] }, 'bestellt');
            await klick('Weitere Aktionen für Muster Stahl GmbH');
            await userEvent.click(await screen.findByRole('menuitem', { name: 'Neue Version festlegen' }));
            expect(a.neueVersionFestlegen).toHaveBeenCalled();
        });
        it('drei Punkte ohne AB: kein „Neue Version festlegen“', async () => {
            zeige({ ...mitFassung, fassungsVorschlaege: [], dokumente: [beleg(5, 'LIEFERSCHEIN', 'LS-1', '2026-09-20')] }, 'bestellt');
            await klick('Weitere Aktionen für Muster Stahl GmbH');
            await screen.findByRole('menu');
            expect(screen.queryByRole('menuitem', { name: 'Neue Version festlegen' })).toBeNull();
        });
    });

    describe('Gutschrift', () => {
        const vorschlag = () => screen.getByRole('group', { name: 'Gutschrift GS-2041 zuordnen' });

        it('nur eine Gutschrift: Betrag mit Minus, Stand und Vorschlag mit Grund und Ziel', () => {
            zeige(mitGutschrift(option()), 'zuordnen');
            expect(screen.getByText('laut Gutschrift')).toBeInTheDocument();
            expect(screen.getByText('Gutschrift GS-2041 ist noch offen')).toBeInTheDocument();
            expect(vorschlag()).toHaveTextContent('Gehört vermutlich zu RE-4711');
            expect(vorschlag()).toHaveTextContent('passt sicher');
            expect(vorschlag()).toHaveTextContent('Nennt Rechnung RE-4711');
            expect(vorschlag()).toHaveTextContent('2026/11/09600 – Garage Musterweg (Max Mustermann)');
            expect(vorschlag()).toHaveTextContent('-100,00 €');
            expect(within(vorschlag()).getByRole('button', { name: 'Mehr zu: Gutschrift zuordnen' })).toBeInTheDocument();
        });
        it('„Zuordnen“, „Gehört nicht dazu“ und „Selbst zuordnen“', async () => {
            const kette = mitGutschrift(option());
            const a = zeige(kette, 'zuordnen');
            await klick('Zuordnen');
            await klick('Gehört nicht dazu');
            await klick('Selbst zuordnen');
            expect(a.gutschriftZuordnen).toHaveBeenCalledWith(kette, GUTSCHRIFT, kette.gutschriftVorschlaege![0].optionen[0]);
            expect(a.gutschriftAblehnen).toHaveBeenCalledWith(kette, GUTSCHRIFT, RECHNUNG);
            expect(a.projektZuordnen).toHaveBeenCalledWith(kette, 20);
        });
        it('hängt sie schon an der Rechnung, heißt es nicht „vermutlich“', () => {
            zeige(mitGutschrift(option({ verbunden: true, sicher: false, hinweis: 'Bitte prüfen: Betrag höher als die Position.' })), 'zuordnen');
            expect(vorschlag()).toHaveTextContent('Gehört zu RE-4711');
            expect(vorschlag()).toHaveTextContent('bitte prüfen');
            expect(vorschlag()).toHaveTextContent('Bitte prüfen: Betrag höher als die Position.');
        });
        it('mehrere Rechnungen: keine ist vorgewählt, erst nach der Wahl geht es weiter', async () => {
            const zweite = option({ sicher: false, rechnung: beleg(10, 'RECHNUNG', 'RE-4712', '2026-09-22', { betragBrutto: 500 }), aufteilung: [], hinweis: 'Ordne zuerst die Rechnung RE-4712 zu.' });
            const kette = mitGutschrift(option({ sicher: false }), zweite);
            const a = zeige(kette, 'zuordnen');
            expect(vorschlag()).toHaveTextContent('Zu welcher Rechnung gehört sie?');
            for (const wahl of screen.getAllByRole('radio')) expect(wahl).not.toBeChecked();
            expect(screen.getByRole('button', { name: 'Zuordnen' })).toBeDisabled();
            expect(vorschlag()).not.toHaveTextContent('Garage Musterweg');

            await userEvent.click(screen.getByRole('radio', { name: /RE-4711/ }));
            expect(vorschlag()).toHaveTextContent('Garage Musterweg');
            await klick('Zuordnen');
            expect(a.gutschriftZuordnen).toHaveBeenCalledWith(kette, GUTSCHRIFT, kette.gutschriftVorschlaege![0].optionen[0]);

            // Die andere ist selbst noch offen: Der Knopf führt zu ihr
            await userEvent.click(screen.getByRole('radio', { name: /RE-4712/ }));
            expect(vorschlag()).toHaveTextContent('Ordne zuerst die Rechnung RE-4712 zu.');
            await klick('RE-4712 zuordnen');
            expect(a.projektZuordnen).toHaveBeenCalledWith({ ...kette, dokumente: [zweite.rechnung] }, 10);
        });
        it('liegt die offene Rechnung in derselben Bestellung, öffnet der Knopf die ganze Bestellung', async () => {
            const offene = { ...RECHNUNG, zugeordnet: false };
            const kette = { ...mitGutschrift(option({ rechnung: offene, aufteilung: [], hinweis: 'Ordne zuerst die Rechnung RE-4711 zu.' })), dokumente: [offene, GUTSCHRIFT] };
            const a = zeige(kette, 'zuordnen');
            await klick('RE-4711 zuordnen');
            expect(a.projektZuordnen).toHaveBeenCalledWith(kette, 9);
        });
        it('nichts gefunden: sagt es und bietet die Suche an', async () => {
            const kette = mitGutschrift();
            const a = zeige(kette, 'zuordnen');
            expect(vorschlag()).toHaveTextContent('Keine passende Rechnung gefunden');
            await klick('Rechnung suchen');
            expect(a.rechnungZurGutschriftSuchen).toHaveBeenCalledWith(kette, GUTSCHRIFT);
            expect(screen.getByRole('button', { name: 'Selbst zuordnen' })).toBeEnabled();
        });
    });
});
