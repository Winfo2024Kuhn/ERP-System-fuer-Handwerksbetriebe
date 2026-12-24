import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MitEinstellung } from '../../testHilfen';
import { DatevEinstellungenKarte } from './DatevEinstellungenKarte';
import { normalisiereKonfiguration } from '../../../../features/monatsabschluss/datevRegeln';
import { zeiterfassungApi } from './zeiterfassungApi';
import type { Konfiguration } from '../../../../features/monatsabschluss/types';

const { toast } = vi.hoisted(() => ({ toast: { error: vi.fn(), success: vi.fn() } }));
vi.mock('../../../ui/toast', () => ({ useToast: () => toast }));

/** Nur Dummy-Daten (DSGVO). */
const MITARBEITER = [
    { id: 1, vorname: 'Max', nachname: 'Mustermann', aktiv: true },
    { id: 3, vorname: 'Moritz', nachname: 'Muster', aktiv: false },
    { id: 2, vorname: 'Erika', nachname: 'Mustermann', aktiv: true },
];
const KATEGORIEN = ['ARBEIT', 'FEIERTAG', 'URLAUB', 'KRANKHEIT', 'FORTBILDUNG', 'ZEITAUSGLEICH', 'KRANKENGELD', 'WIEDEREINGLIEDERUNG'];

let config: Konfiguration;
let puts: Konfiguration[];
let gets: string[];
let putAntwort: { status: number; body: unknown } | null;
let mitarbeiterFehler: boolean;

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

beforeEach(() => {
    vi.clearAllMocks();
    puts = []; gets = []; putAntwort = null; mitarbeiterFehler = false;
    config = {
        version: 2, ziel: 'LODAS', beraterNr: '001234', mandantenNr: '0012', stundenart: 'SOLL',
        zuordnungen: KATEGORIEN.map(kategorie => ({ kategorie, ausgeschlossen: kategorie !== 'ARBEIT', lohnart: kategorie === 'ARBEIT' ? '0200' : '' })),
        personalnummern: [{ mitarbeiterId: 1, personalnummer: '00014', stundenart: null }],
    };
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input);
        if (url === '/api/mitarbeiter') return mitarbeiterFehler ? json({ message: 'Mitarbeiter gerade nicht abrufbar.' }, 500) : json(MITARBEITER);
        expect(url).toBe('/api/settings/datev');
        if (init?.method === 'PUT') {
            const body = JSON.parse(String(init.body)) as Konfiguration;
            puts.push(body);
            if (putAntwort) return json(putAntwort.body, putAntwort.status);
            config = { ...body, version: (config.version ?? 0) + 1 };
            return json(config);
        }
        gets.push(url);
        return json(config);
    }));
});

afterEach(() => vi.unstubAllGlobals());

async function zeige() {
    render(<Karte />);
    return screen.findByRole('textbox', { name: 'Beraternummer' });
}

async function waehle(combobox: string, option: string) {
    fireEvent.click(screen.getByRole('combobox', { name: combobox }));
    fireEvent.click(await screen.findByRole('option', { name: option }));
}

const speichern = () => fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));

const ladeDatev = () => zeiterfassungApi.ladeDatev().then(normalisiereKonfiguration);
const oeffneTeil = (name: 'Zugang & Stunden' | 'Lohnarten' | 'Mitarbeiter') => fireEvent.click(screen.getByRole('radio', { name }));
/** Karte mit ihrem Ladeweg, wie sie der Reiter zusammensetzt. */
const Karte = (props: { onSaved?: () => void }) => (
    <MitEinstellung lade={ladeDatev}>{(einstellung) => <DatevEinstellungenKarte einstellung={einstellung} {...props} />}</MitEinstellung>
);

describe('DatevEinstellungenKarte', () => {
    it('lädt Nummern mit führenden Nullen, Soll als Betriebsstandard und alle Mitarbeiter', async () => {
        const berater = await zeige();
        expect(berater).toHaveValue('001234');
        expect(screen.getByRole('textbox', { name: 'Mandantennummer' })).toHaveValue('0012');
        expect(screen.getByRole('radio', { name: /Soll-Stunden \(laut Arbeitszeitkonto\)/ })).toBeChecked();
        expect(screen.getByRole('note')).toHaveTextContent(/Monats-Soll minus Urlaub, Krankheit, Feiertage usw\..*nichts wird doppelt gezählt/);
        oeffneTeil('Mitarbeiter');
        expect(await screen.findByRole('textbox', { name: 'Personalnummer für Max Mustermann' })).toHaveValue('00014');
        const zeilen = within(screen.getByRole('region', { name: 'Mitarbeiter' })).getAllByRole('row').slice(1);
        expect(zeilen.map(z => within(z).getByRole('rowheader').textContent)).toEqual(['Max Mustermann', 'Erika Mustermann', 'Moritz MusterDeaktiviert']);
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
        expect(screen.getByText('Alles gespeichert')).toBeVisible();
    });

    it('speichert Betrieb auf Ist und einen Mitarbeiter abweichend auf Soll', async () => {
        const onSaved = vi.fn();
        render(<Karte onSaved={onSaved} />);
        fireEvent.click(await screen.findByRole('radio', { name: /Ist-Stunden \(tatsächlich gearbeitet\)/ }));
        expect(screen.queryByRole('note')).not.toBeInTheDocument();
        oeffneTeil('Mitarbeiter');
        await screen.findByRole('textbox', { name: 'Personalnummer für Erika Mustermann' });
        expect(screen.getByRole('combobox', { name: 'Stunden ans Steuerbüro für Max Mustermann' })).toHaveTextContent('Wie Betrieb (Ist-Stunden)');
        fireEvent.change(screen.getByRole('textbox', { name: 'Personalnummer für Erika Mustermann' }), { target: { value: '00016' } });
        await waehle('Stunden ans Steuerbüro für Erika Mustermann', 'Soll-Stunden');
        // Ein Mitarbeiter auf Soll: der Hinweis zu Urlaub/Krankheit/Feiertagen gilt wieder.
        oeffneTeil('Zugang & Stunden');
        expect(screen.getByRole('note')).toBeVisible();
        expect(screen.getByText('Ungespeicherte Änderungen')).toBeVisible();

        speichern();
        await waitFor(() => expect(toast.success).toHaveBeenCalledWith('DATEV-Einstellungen gespeichert.'));
        expect(puts).toHaveLength(1);
        expect(puts[0].stundenart).toBe('IST');
        expect(puts[0].beraterNr).toBe('001234');
        expect(puts[0].personalnummern).toEqual([
            { mitarbeiterId: 1, personalnummer: '00014', stundenart: null },
            { mitarbeiterId: 2, personalnummer: '00016', stundenart: 'SOLL' },
        ]);
        expect(onSaved).toHaveBeenCalled();
        expect(screen.getByText('Alles gespeichert')).toBeVisible();
    });

    it('sperrt die Stunden-Auswahl ohne Personalnummer und setzt sie beim Leeren zurück', async () => {
        await zeige();
        oeffneTeil('Mitarbeiter');
        const erika = await screen.findByRole('combobox', { name: 'Stunden ans Steuerbüro für Erika Mustermann' });
        expect(erika).toBeDisabled();
        expect(erika.parentElement?.parentElement).toHaveAttribute('title', 'Bitte zuerst eine Personalnummer eintragen.');

        await waehle('Stunden ans Steuerbüro für Max Mustermann', 'Ist-Stunden');
        fireEvent.change(screen.getByRole('textbox', { name: 'Personalnummer für Max Mustermann' }), { target: { value: '' } });
        const max = screen.getByRole('combobox', { name: 'Stunden ans Steuerbüro für Max Mustermann' });
        expect(max).toBeDisabled();
        expect(max).toHaveTextContent('Wie Betrieb (Soll-Stunden)');

        speichern();
        await waitFor(() => expect(puts).toHaveLength(1));
        // Leere Personalnummern gehen nicht mit – der Server lehnte sie ab.
        expect(puts[0].personalnummern).toEqual([]);
    });

    it('übernimmt Lohnarten je Art und lässt „Nicht exportieren“ ohne Lohnart', async () => {
        await zeige();
        oeffneTeil('Lohnarten');
        await waehle('Export für Urlaub', 'Lohnart zuordnen');
        fireEvent.change(screen.getByRole('textbox', { name: 'Lohnart für Urlaub' }), { target: { value: '0300' } });
        await waehle('Export für Arbeit', 'Nicht exportieren');
        expect(screen.queryByRole('textbox', { name: 'Lohnart für Arbeit' })).not.toBeInTheDocument();

        speichern();
        await waitFor(() => expect(puts).toHaveLength(1));
        expect(puts[0].zuordnungen.find(z => z.kategorie === 'URLAUB')).toEqual({ kategorie: 'URLAUB', ausgeschlossen: false, lohnart: '0300' });
        expect(puts[0].zuordnungen.find(z => z.kategorie === 'ARBEIT')).toEqual({ kategorie: 'ARBEIT', ausgeschlossen: true, lohnart: '' });
    });

    it('lehnt ungültige oder doppelte Nummern vor dem Speichern ab', async () => {
        const berater = await zeige();
        fireEvent.change(berater, { target: { value: '12,5' } });
        speichern();
        expect(puts).toHaveLength(0);
        expect(toast.error).toHaveBeenCalledWith('Beraternummer: Bitte 4 bis 7 Ziffern und eine Nummer größer als 0 eingeben.');
        expect(screen.getByRole('alert')).toHaveTextContent('Beraternummer');

        fireEvent.change(berater, { target: { value: '001234' } });
        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
        oeffneTeil('Mitarbeiter');
        fireEvent.change(await screen.findByRole('textbox', { name: 'Personalnummer für Erika Mustermann' }), { target: { value: '14' } });
        speichern();
        expect(puts).toHaveLength(0);
        expect(await screen.findByText(/mehrfach vergeben/)).toBeVisible();
    });

    it('kann unvollständige Angaben speichern', async () => {
        config = { version: null, ziel: 'LODAS', beraterNr: null, mandantenNr: null, stundenart: 'SOLL', zuordnungen: [], personalnummern: [] };
        const berater = await zeige();
        fireEvent.change(berater, { target: { value: '1234' } });
        speichern();
        await waitFor(() => expect(puts).toHaveLength(1));
        expect(puts[0]).toMatchObject({ beraterNr: '1234', mandantenNr: '', stundenart: 'SOLL' });
        expect(puts[0].zuordnungen).toHaveLength(8);
    });

    it('behält beim Versionskonflikt den Entwurf und lädt nur auf ausdrücklichen Wunsch neu', async () => {
        putAntwort = { status: 409, body: { message: 'Die DATEV-Einstellungen wurden geändert. Bitte neu laden.' } };
        await zeige();
        const mandant = screen.getByRole('textbox', { name: 'Mandantennummer' });
        fireEvent.change(mandant, { target: { value: '00021' } });
        speichern();

        expect(await screen.findByRole('alert')).toHaveTextContent('Die DATEV-Einstellungen wurden geändert. Bitte neu laden.');
        expect(toast.error).toHaveBeenCalledWith('Die DATEV-Einstellungen wurden geändert. Bitte neu laden.');
        expect(mandant).toHaveValue('00021');
        expect(gets).toHaveLength(1);

        config = { ...config, version: 7, mandantenNr: '99' };
        fireEvent.click(screen.getByRole('button', { name: /Neu laden/ }));
        await waitFor(() => expect(screen.getByRole('textbox', { name: 'Mandantennummer' })).toHaveValue('99'));
        expect(gets).toHaveLength(2);
        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it('zeigt die Meldung des Servers, wenn er die Angaben ablehnt', async () => {
        putAntwort = { status: 400, body: { message: 'Die Lohnart ist unbekannt.' } };
        const berater = await zeige();
        fireEvent.change(berater, { target: { value: '7654' } });
        speichern();
        expect(await screen.findByRole('alert')).toHaveTextContent('Die Lohnart ist unbekannt.');
        expect(screen.queryByRole('button', { name: /Neu laden/ })).not.toBeInTheDocument();
    });

    it('meldet einen Fehler bei den Mitarbeitern, ohne den Entwurf zu verwerfen', async () => {
        mitarbeiterFehler = true;
        const berater = await zeige();
        fireEvent.change(berater, { target: { value: '7654' } });
        oeffneTeil('Mitarbeiter');
        const region = screen.getByRole('region', { name: 'Mitarbeiter' });
        expect(await within(region).findByRole('alert')).toHaveTextContent('Mitarbeiter gerade nicht abrufbar.');

        mitarbeiterFehler = false;
        fireEvent.click(within(region).getByRole('button', { name: 'Neu laden' }));
        expect(await screen.findByRole('textbox', { name: 'Personalnummer für Max Mustermann' })).toBeVisible();
        oeffneTeil('Zugang & Stunden');
        expect(screen.getByRole('textbox', { name: 'Beraternummer' })).toHaveValue('7654');
        expect(gets).toHaveLength(1);
    });

    it('erklärt DATEV, Soll/Ist, „Nicht exportieren“ und Personalnummer per Info-Knopf an Ort und Stelle', async () => {
        await zeige();
        const oeffne = (name: string) => {
            fireEvent.click(screen.getByRole('button', { name: `Mehr zu: ${name}` }));
            return screen.getByRole('dialog', { name });
        };

        expect(oeffne('DATEV einrichten')).toHaveTextContent('Es wird nichts automatisch an DATEV geschickt.');
        fireEvent.keyDown(screen.getByRole('dialog', { name: 'DATEV einrichten' }), { key: 'Escape' });
        // Neben der Betriebs-Auswahl und in der Spalte je Mitarbeiter – derselbe Text.
        expect(oeffne('Stunden ans Steuerbüro')).toHaveTextContent('nichts wird doppelt gezählt');
        fireEvent.keyDown(screen.getByRole('dialog', { name: 'Stunden ans Steuerbüro' }), { key: 'Escape' });
        oeffneTeil('Mitarbeiter');
        await screen.findByRole('textbox', { name: 'Personalnummer für Max Mustermann' });
        const stunden = oeffne('Stunden ans Steuerbüro');
        expect(stunden).toHaveTextContent('nichts wird doppelt gezählt');
        expect(stunden).toHaveTextContent('Mitarbeiter ohne Soll (z. B. Aushilfen) auf „Ist“ stellen');
        fireEvent.keyDown(stunden, { key: 'Escape' });
        oeffneTeil('Lohnarten');
        expect(oeffne('Nicht exportieren')).toHaveTextContent('müssen dort bewusst bestätigt werden');
        fireEvent.keyDown(screen.getByRole('dialog', { name: 'Nicht exportieren' }), { key: 'Escape' });
        oeffneTeil('Mitarbeiter');
        await screen.findByRole('textbox', { name: 'Personalnummer für Max Mustermann' });
        expect(oeffne('Personalnummer')).toHaveTextContent('keine eigene Soll/Ist-Auswahl');
        expect(puts).toHaveLength(0);
    });

    it('zeigt einen Ladefehler der Einstellungen mit „Neu laden“', async () => {
        vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => String(input) === '/api/mitarbeiter'
            ? json(MITARBEITER)
            : json({ message: 'Diese Einstellungen dürfen nur Admins ändern.' }, 403)));
        render(<Karte />);
        expect(await screen.findByRole('alert')).toHaveTextContent('Diese Einstellungen dürfen nur Admins ändern.');
        expect(screen.getByRole('button', { name: 'Neu laden' })).toBeVisible();
    });

    it('behält den Entwurf beim Umschalten und öffnet beim Fehler den Teil, in dem er steckt', async () => {
        fireEvent.change(await zeige(), { target: { value: '7654' } });
        oeffneTeil('Lohnarten');
        await waehle('Export für Urlaub', 'Lohnart zuordnen');
        fireEvent.change(screen.getByRole('textbox', { name: 'Lohnart für Urlaub' }), { target: { value: 'x' } });
        oeffneTeil('Zugang & Stunden');
        expect(screen.getByRole('textbox', { name: 'Beraternummer' })).toHaveValue('7654');

        speichern();
        expect(await screen.findByRole('alert')).toHaveTextContent('Lohnart für Urlaub');
        expect(screen.getByRole('radio', { name: 'Lohnarten' })).toBeChecked();
        expect(puts).toHaveLength(0);

        // Auch der Server nennt die Stelle: Personalnummer steht unter „Mitarbeiter“.
        fireEvent.change(screen.getByRole('textbox', { name: 'Lohnart für Urlaub' }), { target: { value: '0300' } });
        putAntwort = { status: 400, body: { message: 'Die Personalnummer 00014 ist zu lang.' } };
        speichern();
        await waitFor(() => expect(screen.getByRole('radio', { name: 'Mitarbeiter' })).toBeChecked());
        expect(screen.getByRole('alert')).toHaveTextContent('Die Personalnummer 00014 ist zu lang.');
    });
});
