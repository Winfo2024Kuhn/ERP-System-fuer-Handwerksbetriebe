import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { Sachkonto } from '../../../types';
import { klar, stubbeKasse, zeige } from '../kasseTestdaten';
import { EinnahmeDialog } from './EinnahmeDialog';

const sachkonten = [{ id: 8, nummer: '8400', bezeichnung: 'Erlöse', kontoTyp: 'ERTRAG', aktiv: true, sortierung: 1 }] as Sachkonto[];
const PFAD = '/api/buchhaltung/kassenbuch/buchungen';

function oeffne(rechnungen: unknown[] = [{ id: 5, dokumentNummer: 'RE-2026-014', datum: '2026-12-01', bruttoBetrag: 119, kundeName: 'Max Mustermann' }]) {
    const anfragen = stubbeKasse((a) => a.pfad === PFAD ? { id: 9 }
        : a.pfad.endsWith('/offene-ausgangsrechnungen') ? rechnungen : undefined);
    const onGebucht = vi.fn();
    zeige(<EinnahmeDialog sachkonten={sachkonten} onClose={vi.fn()} onGebucht={onGebucht} />);
    return { onGebucht, gebucht: () => anfragen.filter((a) => a.pfad === PFAD) };
}
const speichern = () => screen.getByRole('button', { name: 'Speichern' });
const tippe = (name: string, value: string) => fireEvent.change(screen.getByLabelText(name), { target: { value } });

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

describe('Geld eingenommen', () => {
    it('übernimmt den Betrag der bezahlten Rechnung', async () => {
        const { onGebucht, gebucht } = oeffne();
        expect(await screen.findByText('Wähl zuerst eine Rechnung oder „Ohne Rechnung“.')).toBeVisible();
        fireEvent.click(await screen.findByRole('radio', { name: /RE-2026-014/ }));
        expect(screen.getByLabelText('Von wem?')).toHaveValue('Max Mustermann');
        fireEvent.click(speichern());
        await waitFor(() => expect(onGebucht).toHaveBeenCalled());
        expect(gebucht()[0].inhalt).toMatchObject({ art: 'GELD_EINGENOMMEN', ausgangsrechnungId: 5, betragBrutto: 119, gegenpartei: 'Max Mustermann' });
        expect(gebucht()[0].inhalt).toMatchObject({ restErlassen: false });
        expect(await screen.findByText(/RE-2026-014 ist bezahlt, 119,00\s€ bar bekommen\. Quittung liegt an der Buchung\./)).toBeVisible();
    });

    it('zeigt den Kunden an der Rechnung und findet sie über seinen Namen', async () => {
        oeffne([...Array(7)].map((_, i) => ({ id: i + 1, dokumentNummer: `RE-${i + 1}`, datum: '2026-12-01', bruttoBetrag: 10, kundeName: i === 3 ? 'Erika Beispiel' : null })));
        fireEvent.change(await screen.findByLabelText('Rechnung suchen'), { target: { value: 'erika' } });
        expect(screen.getByRole('radio', { name: /RE-4.*Erika Beispiel/ })).toBeVisible();
        expect(screen.queryByRole('radio', { name: /RE-1/ })).toBeNull();
    });

    it('fragt ohne Rechnung nach Betrag und Zweck', async () => {
        const { onGebucht, gebucht } = oeffne();
        fireEvent.click(await screen.findByRole('radio', { name: /Ohne Rechnung/ }));
        tippe('Wie viel hast du bekommen?', '50');
        expect(screen.getByText('Schreib dazu, wofür das Geld war.')).toBeVisible();
        tippe('Wofür?', 'Schrott verkauft');
        tippe('Von wem?', 'Schrotthandel Beispiel');
        fireEvent.click(speichern());
        await waitFor(() => expect(onGebucht).toHaveBeenCalled());
        expect(gebucht()[0].inhalt).toMatchObject({ betragBrutto: 50, beschreibung: 'Schrott verkauft', sachkontoId: 8, ausgangsrechnungId: null });
    });
});

/** Rechnung über 1.190 € mit 2 % Skonto bis 12.01.2027, schon 190 € gutgeschrieben. */
const MIT_SKONTO = {
    id: 5, dokumentNummer: 'RE-2027-001', datum: '2027-01-02', bruttoBetrag: 1190, offenerBetrag: 1000, kundeName: 'Max Mustermann',
    skontoProzent: 2, skontoTage: 10, skontoFrist: '2027-01-12', skontoBetrag: 20,
};

describe('Geld eingenommen: Rechnung mit Skonto', () => {
    beforeEach(() => vi.useFakeTimers({ toFake: ['Date'], now: new Date(2027, 0, 11, 9) }));
    afterEach(() => vi.useRealTimers());

    const waehle = async (rechnung: object = MIT_SKONTO) => {
        const lage = oeffne([rechnung]);
        fireEvent.click(await screen.findByRole('radio', { name: /RE-2027-001/ }));
        return lage;
    };
    const setzeDatum = (deutsch: string) => {
        fireEvent.click(screen.getByLabelText('Wann?'));
        const feld = screen.getByPlaceholderText(/TT\.MM\.JJJJ/);
        fireEvent.change(feld, { target: { value: deutsch } });
        fireEvent.keyDown(feld, { key: 'Enter' });
    };
    const andererBetrag = (wert: string) => {
        fireEvent.click(screen.getByRole('button', { name: 'Anderer Betrag' }));
        tippe('Wie viel hast du bekommen?', wert);
    };

    it('zieht in der Frist das Skonto vom Rest nach Gutschrift ab und erklärt es', async () => {
        const { gebucht } = await waehle();
        expect(screen.getByTestId('erwarteter-betrag')).toHaveTextContent('980,00 €');
        expect(screen.getByText(/Rest nach Gutschrift 1\.000,00\s€ − 2\s% Skonto 20,00\s€, Frist bis 12\.01\.2027/)).toBeVisible();
        expect(await screen.findByTestId('danach')).toHaveTextContent('1.280,00 €');
        fireEvent.click(speichern());
        await waitFor(() => expect(gebucht()).toHaveLength(1));
        expect(gebucht()[0].inhalt).toMatchObject({ betragBrutto: 980, belegDatum: '2027-01-11', restErlassen: false });
        expect(await screen.findByText(/RE-2027-001 ist bezahlt, 980,00\s€ bar bekommen\./)).toBeVisible();
    });

    it('rechnet bei anderem Datum neu, ein eigener Betrag bleibt stehen', async () => {
        vi.setSystemTime(new Date(2027, 0, 14, 9));
        await waehle();
        setzeDatum('13.01.2027');
        expect(screen.getByTestId('erwarteter-betrag')).toHaveTextContent('1.000,00 €');
        expect(screen.getByText('Voller Betrag, die Skontofrist ist am 12.01.2027 abgelaufen.')).toBeVisible();
        andererBetrag('980');
        expect(speichern()).toBeDisabled();
        setzeDatum('12.01.2027');
        expect(screen.getByLabelText('Wie viel hast du bekommen?')).toHaveValue('980');
        expect(speichern()).toBeEnabled();
    });

    it('bucht bei einem falschen Betrag keinen Teil der Eingabe', async () => {
        await waehle();
        andererBetrag('980,005');
        expect(speichern()).toBeDisabled();
    });

    it('nimmt kein Datum in der Zukunft', async () => {
        await waehle();
        setzeDatum('12.01.2027');
        expect(screen.getByText('Das Datum liegt außerhalb des erlaubten Zeitraums.')).toBeVisible();
        expect(screen.getByLabelText('Wann?')).toHaveTextContent('11.01.2027');
    });

    it('holt den Haken für den Rest ins Bild, sobald er erscheint', async () => {
        const scrollen = vi.fn();
        HTMLElement.prototype.scrollIntoView = scrollen;
        await waehle();
        andererBetrag('980');
        expect(scrollen).not.toHaveBeenCalled();
        tippe('Wie viel hast du bekommen?', '9');
        expect(scrollen).toHaveBeenCalledTimes(1);
        expect(scrollen).toHaveBeenCalledWith({ block: 'nearest' });
        tippe('Wie viel hast du bekommen?', '90');
        expect(scrollen).toHaveBeenCalledTimes(1);
        Reflect.deleteProperty(HTMLElement.prototype, 'scrollIntoView');
    });

    it('bucht einen Rest ohne Skonto erst, wenn er ausdrücklich erlassen ist', async () => {
        const { gebucht } = await waehle();
        andererBetrag('500');
        expect(screen.getByText('Es fehlen 500,00 €.', { normalizer: klar })).toBeVisible();
        expect(screen.getByText('War das nur eine Anzahlung, muss die Rechnung offen bleiben. Dann speichere hier nicht.')).toBeVisible();
        expect(speichern()).toBeDisabled();
        fireEvent.click(screen.getByRole('checkbox', { name: 'Den Rest verlange ich nicht mehr' }));
        fireEvent.click(speichern());
        await waitFor(() => expect(gebucht()).toHaveLength(1));
        expect(gebucht()[0].inhalt).toMatchObject({ betragBrutto: 500, restErlassen: true });
    });

    it('nimmt die Zusage und den eigenen Betrag bei einer anderen Rechnung nicht mit', async () => {
        oeffne([MIT_SKONTO, { ...MIT_SKONTO, id: 6, dokumentNummer: 'RE-2027-002', offenerBetrag: 200, skontoBetrag: 4 }]);
        fireEvent.click(await screen.findByRole('radio', { name: /RE-2027-001/ }));
        andererBetrag('500');
        fireEvent.click(screen.getByRole('radio', { name: /RE-2027-002/ }));
        expect(screen.getByTestId('erwarteter-betrag')).toHaveTextContent('196,00 €');
        expect(screen.queryByLabelText('Wie viel hast du bekommen?')).not.toBeInTheDocument();
    });

    it('zeigt in der Liste, was noch offen ist', async () => {
        oeffne([MIT_SKONTO]);
        expect(await screen.findByRole('radio', { name: /RE-2027-001.*1\.000,00\s€/ })).toBeVisible();
    });
});
