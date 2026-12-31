import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import { ToastProvider } from '../../../components/ui/toast';
import type { Beleg, Sachkonto, Zahlungsart } from '../../../types';
import { beleg, belegSeite, stubbeBelege } from '../belegTestdaten';
import type { BelegAnsicht } from '../belegeApi';
import { BelegBearbeitenFenster, PruefFenster } from './PruefFenster';

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
const sachkonten = [
    { id: 4, nummer: '4980', bezeichnung: 'Betriebsbedarf', kontoTyp: 'AUFWAND', aktiv: true, sortierung: 1 },
    { id: 5, nummer: '4530', bezeichnung: 'Tanken', kontoTyp: 'AUFWAND', aktiv: true, sortierung: 2 },
] as Sachkonto[];
const zahlungsarten = ['Bar', 'EC-Karte', 'Überweisung', 'Rechnung', 'PayPal'].map((bezeichnung, i) => ({ id: i, bezeichnung, aktiv: true, sortierung: i })) as Zahlungsart[];

const barBon = (id: number, teil: Partial<Beleg> = {}) => beleg({
    id, belegKategorie: 'KASSE_AUSGABE', zahlungsart: 'Bar', dokumentTyp: 'BELEG', lieferantName: null, seite: 'KASSE', platz: 'KASSE',
    kiVorgeschlagenerLieferant: `Baumarkt Beispiel ${id}`, betragBrutto: 20, mwstSatz: 19, betragNetto: 16.81,
    vorschlagSachkonto: { id: 4, nummer: '4980', bezeichnung: 'Betriebsbedarf', quelle: 'KI', begruendung: 'Schrauben und Dübel' }, ...teil,
});

interface Aufbau {
    belege: Beleg[];
    quellen?: BelegAnsicht[];
    antwort?: (id: number, anfrage: Record<string, unknown>) => Response;
    lieferanten?: unknown[];
    saldo?: number;
    /** Statt des Stapels genau diesen Beleg bearbeiten. */
    einzeln?: number;
}

function oeffne({ belege, quellen = ['bar'], antwort, lieferanten = [], saldo = 300, einzeln }: Aufbau) {
    const gespeichert: { id: number; anfrage: Record<string, unknown> }[] = [];
    let offen = [...belege];
    stubbeBelege({
        liste: () => belegSeite(offen),
        sonst: (url, init) => {
            if (url.pathname === '/api/buchhaltung/kasse/saldo') return json({ saldo, mindestbestand: 0 });
            if (url.pathname === '/api/lieferanten') return json({ lieferanten, gesamt: lieferanten.length });
            const treffer = /^\/api\/buchhaltung\/belege\/(\d+)$/.exec(url.pathname);
            if (!treffer) return undefined;
            const id = Number(treffer[1]);
            if (init?.method !== 'PUT') return json(belege.find((b) => b.id === id));
            const anfrage = JSON.parse(String(init.body)) as Record<string, unknown>;
            gespeichert.push({ id, anfrage });
            const eigene = antwort?.(id, anfrage);
            if (eigene) return eigene;
            offen = offen.filter((b) => b.id !== id);
            return json({ ...belege.find((b) => b.id === id), ...anfrage, status: 'VALIDIERT' });
        },
    });
    const onClose = vi.fn();
    const onGeaendert = vi.fn();
    const router = createMemoryRouter([{ path: '*', element: (
        <ToastProvider><ConfirmProvider>
            {einzeln ? <BelegBearbeitenFenster belegId={einzeln} stammdaten={{ sachkonten, zahlungsarten }} onClose={onClose} onGeaendert={onGeaendert} /> : <PruefFenster titel="Bar-Bons prüfen" quellen={quellen} stammdaten={{ sachkonten, zahlungsarten }} onClose={onClose} onGeaendert={onGeaendert} />}
        </ConfirmProvider></ToastProvider>
    ) }]);
    render(<RouterProvider router={router} />);
    return { gespeichert, onClose, onGeaendert };
}

const knopf = (name: string | RegExp) => screen.findByRole('button', { name });
/** Betrag im Text mit geschütztem Leerzeichen vergleichen. */
const folge = async () => (await screen.findByTestId('folge')).textContent?.replace(/\u00a0/g, ' ');

afterEach(() => { cleanup(); vi.unstubAllGlobals(); localStorage.clear(); });

describe('Prüffenster', () => {
    it('trägt einen Bar-Bon mit dem Vorschlag ein, zeigt den nächsten und am Ende den Fertig-Zustand', async () => {
        const { gespeichert, onClose, onGeaendert } = oeffne({ belege: [barBon(1), barBon(2)] });
        expect(await screen.findByText('Baumarkt Beispiel 1')).toBeVisible();
        expect(screen.getByRole('progressbar', { name: 'Fortschritt' })).toHaveAttribute('aria-valuetext', '0 von 2 erledigt');
        await waitFor(async () => expect(await folge()).toBe('Steht danach in Kasse. Bargeld danach: 280,00 €.'));
        fireEvent.click(await knopf('Eintragen & nächster Bon'));

        expect(await screen.findByText('Baumarkt Beispiel 2')).toBeVisible();
        // Im Fenster selbst, nicht als Einblendung über dem nächsten Beleg.
        expect(within(screen.getByRole('dialog')).getByText(/^Beleg gespeichert\. Steht jetzt in/)).toHaveAttribute('role', 'status');
        expect(gespeichert[0]).toMatchObject({ id: 1, anfrage: { status: 'VALIDIERT', zahlungsart: 'Bar', sachkontoId: 4, zahlungsstatus: 'BEZAHLT' } });
        fireEvent.click(await knopf('In die Kasse eintragen'));

        expect(await screen.findByRole('heading', { name: 'Alle Bar-Bons sind geprüft' })).toBeVisible();
        expect(screen.getByText(/2 erledigt, zusammen 40,00/)).toBeVisible();
        expect(onGeaendert).toHaveBeenCalledTimes(2);
        fireEvent.click(await knopf('Schließen'));
        expect(onClose).toHaveBeenCalled();
    });

    it('rechnet die Folge beim Umstellen auf EC-Karte sofort mit und blendet Konto und Projekt aus', async () => {
        oeffne({ belege: [barBon(1)] });
        expect(await screen.findByRole('heading', { name: 'Wofür war das?' })).toBeVisible();
        fireEvent.click(await knopf('Zahlweg wechseln'));
        fireEvent.click(await screen.findByRole('radio', { name: 'EC-Karte' }));
        expect(await folge()).toBe('Kommt nicht in die Kasse. Wartet danach unter Belege, Noch zu prüfen.');
        expect(screen.queryByRole('heading', { name: 'Wofür war das?' })).not.toBeInTheDocument();
        expect(await knopf('Speichern')).toBeEnabled();
    });

    it('sperrt den Knopf mit sichtbarem Grund, solange das Konto fehlt', async () => {
        oeffne({ belege: [barBon(1, { vorschlagSachkonto: null })] });
        expect(await folge()).toBe('Bar bezahlt: Wähl noch aus, wofür das war.');
        expect(await knopf('In die Kasse eintragen')).toBeDisabled();
    });

    it('speichert mit Enter, aber nicht aus einem mehrzeiligen Feld', async () => {
        const { gespeichert } = oeffne({ belege: [barBon(1, { mimeType: null })] });
        fireEvent.click(await knopf('Angaben bearbeiten'));
        fireEvent.keyDown(screen.getByLabelText('Notiz'), { key: 'Enter' });
        expect(gespeichert).toHaveLength(0);
        fireEvent.keyDown(screen.getByLabelText('Betrag'), { key: 'Enter' });
        await waitFor(() => expect(gespeichert).toHaveLength(1));
    });

    describe('nur mit der Tastatur', () => {
        const flaeche = () => screen.findByRole('group', { name: 'Beleg prüfen' });
        const enter = async (teil = {}) => fireEvent.keyDown(await flaeche(), { key: 'Enter', ...teil });
        const mitBild = (id: number) => barBon(id, { mimeType: 'image/png', originalDateiname: `bon-${id}.png` });

        it('Enter führt erst zum Knopf und speichert beim zweiten Mal; der nächste Beleg fängt wieder vorn an', async () => {
            const { gespeichert } = oeffne({ belege: [mitBild(1), mitBild(2)] });
            fireEvent.load(await screen.findByRole('img', { name: 'bon-1.png' }));
            expect(screen.getByText('Beleg angesehen? Enter führt zum Knopf, noch einmal Enter speichert.')).toBeInTheDocument();
            await enter();
            expect(gespeichert).toHaveLength(0);
            expect(await knopf('Eintragen & nächster Bon')).toHaveFocus();
            expect(screen.getByText('Enter speichert.')).toBeInTheDocument();
            await enter();
            fireEvent.load(await screen.findByRole('img', { name: 'bon-2.png' }));
            expect(gespeichert.map((g) => g.id)).toEqual([1]);
            await enter();
            expect(gespeichert).toHaveLength(1);
        });

        it('wartet, bis der Beleg zu sehen ist, und ignoriert eine gedrückt gehaltene Taste', async () => {
            const { gespeichert } = oeffne({ belege: [mitBild(1)] });
            const bild = await screen.findByRole('img', { name: 'bon-1.png' });
            expect(screen.getByText('Der Beleg lädt noch. Danach geht es mit Enter weiter.')).toBeInTheDocument();
            await enter();
            await enter();
            expect(gespeichert).toHaveLength(0);
            fireEvent.load(bild);
            await enter();
            expect(fireEvent.keyDown(await knopf('In die Kasse eintragen'), { key: 'Enter', repeat: true })).toBe(false);
            expect(gespeichert).toHaveLength(0);
        });

        it('hat der Nutzer schon etwas getan, reicht ein Enter', async () => {
            const { gespeichert } = oeffne({ belege: [mitBild(1)] });
            fireEvent.load(await screen.findByRole('img', { name: 'bon-1.png' }));
            fireEvent.keyDown(await flaeche(), { key: 'Shift' });
            fireEvent.pointerDown(await flaeche());
            await enter();
            await waitFor(() => expect(gespeichert).toHaveLength(1));
        });
    });

    it('ein Doppelklick auf den Knopf speichert nur einen Beleg', async () => {
        const { gespeichert } = oeffne({ belege: [barBon(1)] });
        fireEvent.click(await knopf('In die Kasse eintragen'), { detail: 2 });
        expect(gespeichert).toHaveLength(0);
    });

    it('fragt nach, bevor Eingaben beim Überspringen verloren gehen', async () => {
        oeffne({ belege: [barBon(1), barBon(2)] });
        fireEvent.click(await knopf('Angaben bearbeiten'));
        fireEvent.change(screen.getByLabelText('Beschreibung'), { target: { value: 'Dübel' } });
        fireEvent.click(await knopf('Überspringen'));
        const frage = await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' });
        fireEvent.click(within(frage).getByRole('button', { name: 'Weiter bearbeiten' }));
        expect(screen.getByLabelText('Beschreibung')).toHaveValue('Dübel');
    });

    it('schlägt bei einer Rechnung ohne Lieferant den ähnlichen vor und ordnet ihn zu', async () => {
        const rechnung = beleg({ id: 7, dokumentTyp: 'RECHNUNG', belegKategorie: 'BANK', zahlungsart: 'Rechnung', lieferantName: null, seite: 'BELEGE',
            kiVorgeschlagenerLieferant: 'Stahlhandel Muster GmbH & Co. KG' });
        const { gespeichert } = oeffne({ belege: [rechnung], quellen: ['rechnungen'], lieferanten: [{ id: 33, lieferantenname: 'Stahlhandel Muster', vorauskasse: false }],
            antwort: () => json({ ...rechnung, lieferantId: 33, status: 'VALIDIERT', platz: 'RECHNUNGEN' }) });
        expect(await folge()).toBe('Klär zuerst, von wem die Rechnung ist.');
        fireEvent.click(await knopf('Zuordnen'));
        await waitFor(async () => expect(await folge()).toBe('Steht danach in Rechnungen und Offene Posten.'));
        fireEvent.click(await knopf('Speichern'));
        await waitFor(() => expect(gespeichert[0].anfrage).toMatchObject({ lieferantId: 33 }));
        // „Noch nicht“ stand nur vorn, niemand hat es gewählt: Der Server entscheidet, die Meldung nennt seinen Stand.
        expect(gespeichert[0].anfrage).not.toHaveProperty('zahlungsstatus');
        expect(await screen.findByText('Beleg gespeichert. Steht jetzt in Rechnungen.')).toBeVisible();
        expect(gespeichert[0].anfrage).not.toHaveProperty('dokumentTyp');
    });

    it('sagt schon vorher, wie viel Bargeld fehlt, und bietet die passende Buchung an', async () => {
        oeffne({ belege: [barBon(1, { betragBrutto: 50 })], saldo: 20 });
        expect(await screen.findByText(/Es fehlen 30,00/)).toBeVisible();
        expect(await knopf('Eigenes Geld einlegen')).toBeVisible();
        expect(await knopf('In die Kasse eintragen')).toBeDisabled();
    });

    it('zeigt die Zahlen des Servers, wenn er zu wenig Bargeld meldet, und behält die Eingaben', async () => {
        oeffne({ belege: [barBon(1)], antwort: () => json({ message: 'Zu wenig', projizierterSaldo: -15, mindestbestand: 0 }, 409) });
        fireEvent.click(await knopf('In die Kasse eintragen'));
        expect(await screen.findByText(/Es fehlen 15,00/)).toBeVisible();
        expect(screen.getByText('Baumarkt Beispiel 1')).toBeVisible();
    });
});

describe('Konto inzwischen gelöscht', () => {
    it.each(['message', 'error'])('zeigt den Satz des Servers (%s) und behält die Eingaben', async (feld) => {
        const { onGeaendert } = oeffne({ belege: [barBon(1)], antwort: () => json({ [feld]: 'Dieses Konto gibt es nicht mehr. Wähl es neu aus.' }, 400) });
        fireEvent.click(await knopf('In die Kasse eintragen'));
        expect(await screen.findByText('Dieses Konto gibt es nicht mehr. Wähl es neu aus.')).toBeVisible();
        expect(await knopf('In die Kasse eintragen')).toBeEnabled();
        expect(onGeaendert).not.toHaveBeenCalled();
    });
});

describe('Server lehnt ab, ohne dass Bargeld fehlt', () => {
    it.each([
        'Die Rechnung wird gerade gespeichert. Bitte versuche es gleich noch einmal.',
        'Diese Rechnung ist als Lagerbestellung markiert.',
        'Die Kosten dieser Rechnung sind unter Bestellungen schon zugeordnet.',
    ])('zeigt bei 409 den Satz des Servers, behält die Eingaben und lässt es noch einmal zu: %s', async (satz) => {
        const { onGeaendert } = oeffne({ belege: [barBon(1)], antwort: () => json({ message: satz }, 409) });
        fireEvent.click(await knopf('Angaben bearbeiten'));
        fireEvent.change(screen.getByLabelText('Beschreibung'), { target: { value: 'Dübel' } });
        fireEvent.click(await knopf('In die Kasse eintragen'));
        expect(await screen.findByText(satz)).toBeVisible();
        expect(screen.queryByText(/Es fehlen/)).toBeNull();
        expect(screen.getByLabelText('Beschreibung')).toHaveValue('Dübel');
        expect(await knopf('In die Kasse eintragen')).toBeEnabled();
        expect(onGeaendert).not.toHaveBeenCalled();
    });
});

describe('Rechnung, die schon bezahlt sein muss', () => {
    const rechnung = (teil: Partial<Beleg>) => beleg({ id: 7, dokumentTyp: 'RECHNUNG', belegKategorie: 'BANK', zahlungsart: 'Rechnung', lieferantId: 8, seite: 'BELEGE', ...teil });

    it.each([['VORAUSKASSE', 'Bei diesem Lieferanten zahlst du im Voraus.'], ['LAUT_RECHNUNG', 'Laut Rechnung schon bezahlt.']] as const)('%s: bezahlt steht vorn und sagt warum', async (grund, satz) => {
        const { gespeichert } = oeffne({ belege: [rechnung({ zahlstandVorschlag: { bezahlt: true, grund } })], quellen: ['rechnungen'] });
        expect(await screen.findByText('Vom Bankkonto bezahlt am 09.09.2026')).toBeVisible();
        expect(screen.getByText(satz)).toBeVisible();
        fireEvent.click(await knopf('Speichern'));
        await waitFor(() => expect(gespeichert[0]?.anfrage).toMatchObject({ zahlungsart: 'Überweisung', zahlungsstatus: 'BEZAHLT', bezahltAm: '2026-09-09' }));
    });

    it('lässt sich umwählen, dann gilt die eigene Wahl ohne Begründung', async () => {
        const { gespeichert } = oeffne({ belege: [rechnung({ zahlstandVorschlag: { bezahlt: true, grund: 'VORAUSKASSE' } })], quellen: ['rechnungen'] });
        fireEvent.click(await knopf('Zahlweg wechseln'));
        fireEvent.click(await screen.findByRole('radio', { name: 'Noch nicht' }));
        expect(screen.queryByText('Bei diesem Lieferanten zahlst du im Voraus.')).toBeNull();
        fireEvent.click(await knopf('Speichern'));
        await waitFor(() => expect(gespeichert[0]?.anfrage).toMatchObject({ zahlungsstatus: 'OFFEN' }));
    });

    it('stellt sich um, sobald ein Vorauskasse-Lieferant zugeordnet ist', async () => {
        oeffne({ belege: [rechnung({ lieferantId: null, lieferantName: null, kiVorgeschlagenerLieferant: 'Stahlhandel Muster GmbH & Co. KG' })], quellen: ['rechnungen'],
            lieferanten: [{ id: 33, lieferantenname: 'Stahlhandel Muster', vorauskasse: true }] });
        expect(await screen.findByRole('radio', { name: 'Noch nicht' })).toBeChecked();
        fireEvent.click(await knopf('Zuordnen'));
        expect(await screen.findByText('Bei diesem Lieferanten zahlst du im Voraus.')).toBeVisible();
        expect(screen.getByRole('radio', { name: 'Bank' })).toBeChecked();
    });
});

describe('Bareinnahme', () => {
    const einnahme = barBon(9, { belegKategorie: 'KASSE_EINNAHME', status: 'VALIDIERT', vorschlagSachkonto: null });
    it('bietet keine andere Zahlungsart an und nennt den Ausweg', async () => {
        oeffne({ belege: [einnahme], einzeln: 9 });
        expect(await screen.findByText('Bar eingenommen')).toBeVisible();
        expect(screen.getByText('War es doch kein Bargeld? Dann verwirf den Beleg.')).toBeVisible();
        expect(screen.queryByRole('button', { name: 'Zahlweg wechseln' })).toBeNull();
        expect(screen.queryByRole('button', { name: 'Art des Belegs wechseln' })).toBeNull();
        expect(await knopf('Beleg verwerfen')).toBeEnabled();
    });
    it('verweist nach dem Monatsabschluss aufs Stornieren', async () => {
        oeffne({ belege: [{ ...einnahme, festgeschrieben: true }], einzeln: 9 });
        expect(await screen.findByText('War es doch kein Bargeld? Dann schließ das Fenster und storniere die Buchung.')).toBeVisible();
    });
});

describe('Abgeschlossener Monat', () => {
    it('zeigt die Absage am Fenster, behält die Eingaben und räumt sie beim Bearbeiten weg', async () => {
        const { onGeaendert } = oeffne({ belege: [barBon(1)], antwort: () => json({ message: 'Der Monat dieses Datums ist bereits abgeschlossen.', hinweis: 'Nimm als Datum einen Tag im laufenden Monat und schreib dir das echte Datum dazu. Abgeschlossene Monate bleiben unverändert.' }, 409) });
        fireEvent.click(await knopf('Angaben bearbeiten'));
        fireEvent.change(screen.getByLabelText('Beschreibung'), { target: { value: 'Dübel' } });
        fireEvent.click(await knopf('In die Kasse eintragen'));
        const absage = await screen.findByText('Der Monat dieses Datums ist bereits abgeschlossen. Nimm als Datum einen Tag im laufenden Monat und schreib dir das echte Datum dazu. Abgeschlossene Monate bleiben unverändert.');
        expect(within(screen.getByRole('dialog')).getByRole('alert')).toContainElement(absage);
        expect(screen.getByLabelText('Beschreibung')).toHaveValue('Dübel');
        expect(onGeaendert).not.toHaveBeenCalled();
        fireEvent.change(screen.getByLabelText('Beschreibung'), { target: { value: 'Schrauben' } });
        expect(screen.queryByText(/bereits abgeschlossen/)).toBeNull();
    });
});

describe('Abgeschlossener Monat, Angaben zugeklappt', () => {
    it('klappt Datum und Notiz auf und lässt sie beim Tippen offen', async () => {
        oeffne({ belege: [barBon(1)], antwort: () => json({ message: 'Der Monat ist zu.', hinweis: 'Nimm als Datum einen Tag im laufenden Monat.' }, 409) });
        fireEvent.click(await knopf('In die Kasse eintragen'));
        fireEvent.change(await screen.findByLabelText('Notiz'), { target: { value: 'Bon vom 9.9.' } });
        expect(screen.queryByRole('alert')).toBeNull();
        expect(screen.getByLabelText('Datum auf dem Beleg')).toBeVisible();
    });
});

describe('Rechnung, die es schon gibt', () => {
    it('sagt vor und nach dem Speichern, dass sie bezahlt bleibt und wo das zu ändern ist', async () => {
        const doppelt = beleg({ id: 7, status: 'VALIDIERT', dokumentTyp: 'RECHNUNG', belegKategorie: 'BANK', zahlungsart: 'Überweisung', belegNummer: 'RE-1', lieferantId: 8, seite: 'BELEGE', platz: 'RECHNUNGEN',
            eingangsrechnungBezahlt: null, vorhandenesDokument: { dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-1', bezahlt: true, offenWeil: null } });
        const { gespeichert } = oeffne({ belege: [doppelt], einzeln: 7, antwort: () => json({ ...doppelt, uebernahme: 'SCHON_VORHANDEN' }) });
        expect(await folge()).toBe('Steht danach in Rechnungen. In die Kasse kommt nichts.');
        // Zahldatum unbekannt: keins behaupten; beim Umwählen gilt wieder die übliche Vorbelegung.
        expect(screen.getByText('Vom Bankkonto bezahlt')).toBeVisible();
        fireEvent.click(await knopf('Zahlweg wechseln'));
        fireEvent.click(await screen.findByRole('radio', { name: 'EC-Karte' }));
        expect(screen.getByLabelText('Bezahlt am')).toHaveTextContent('09.09.2026');
        fireEvent.click(await screen.findByRole('radio', { name: 'Noch nicht' }));
        expect(await folge()).toMatch(/^Rechnung RE-1 ist schon als bezahlt eingetragen und bleibt es\. Stimmt das nicht, nimm in Offene Posten/);
        fireEvent.click(await knopf('Speichern'));
        expect(await screen.findByText(/^Beleg gespeichert\. Rechnung RE-1 war schon da und bleibt als bezahlt eingetragen\./)).toBeVisible();
        expect(gespeichert[0].anfrage).toMatchObject({ zahlungsstatus: 'OFFEN' });
    });
});

describe('Belege ohne Datum', () => {
    const gebucht = barBon(1, { status: 'VALIDIERT', sachkontoId: 4, belegDatum: null });
    const neu = beleg({ id: 2, status: 'NEU', dokumentTyp: 'BELEG', belegKategorie: 'BANK', zahlungsart: 'EC-Karte', seite: 'BELEGE', belegDatum: null, betragBrutto: 30 });
    const trageDatumEin = async () => {
        fireEvent.click(await screen.findByLabelText('Datum auf dem Beleg'));
        fireEvent.click(await knopf('Heute'));
    };

    it('sagt warum, verlangt das Datum, geht geprüft und ungeprüft der Reihe nach durch und meldet das Ende', async () => {
        const { gespeichert } = oeffne({ belege: [gebucht, neu], quellen: ['ohnedatum'] });
        expect(await screen.findByText('Ohne Datum gehört ein Beleg in keinen Monat. Trag es ein, dann geht der Abschluss weiter.')).toBeVisible();
        expect(await folge()).toBe('Das Datum fehlt noch.');
        // Schon gebucht: Hier wird nichts mehr in die Kasse eingetragen.
        expect(await knopf('Speichern & nächster Beleg')).toBeDisabled();
        await trageDatumEin();
        fireEvent.click(await knopf('Speichern & nächster Beleg'));
        await waitFor(() => expect(screen.getByRole('progressbar', { name: 'Fortschritt' })).toHaveAttribute('aria-valuetext', '1 von 2 erledigt'));
        await waitFor(async () => expect(await folge()).toBe('Das Datum fehlt noch.'));
        await trageDatumEin();
        fireEvent.click(await knopf('Speichern'));
        expect(await screen.findByRole('heading', { name: 'Alle Belege ohne Datum sind erledigt' })).toBeVisible();
        // Eine Summe quer über Bar und Bank sagt hier nichts.
        expect(screen.getByText('2 erledigt.')).toBeVisible();
        expect(screen.queryByText(/gehört ein Beleg in keinen Monat/)).toBeNull();
        expect(gespeichert.map((g) => g.id)).toEqual([1, 2]);
        expect(gespeichert[0].anfrage.belegDatum).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    });

    it('zählt einen nur zwischengespeicherten Beleg als erledigt, sobald er ein Datum hat', async () => {
        const { gespeichert } = oeffne({ belege: [neu], quellen: ['ohnedatum'] });
        await trageDatumEin();
        fireEvent.click(await knopf('Zwischenspeichern'));
        expect(await screen.findByRole('heading', { name: 'Alle Belege ohne Datum sind erledigt' })).toBeVisible();
        expect(gespeichert[0].anfrage).not.toHaveProperty('status');
    });
});

describe('Zwischenspeichern', () => {
    it('hebt Angaben auf, ohne den Beleg als geprüft zu melden', async () => {
        const { gespeichert } = oeffne({ belege: [barBon(1, { vorschlagSachkonto: null })] });
        fireEvent.click(await knopf('Zwischenspeichern'));
        await waitFor(() => expect(gespeichert).toHaveLength(1));
        expect(gespeichert[0].anfrage).not.toHaveProperty('status');
    });

    it('speichert mit ungültiger Zahl nicht, nennt den Grund am Feld und behält die Eingabe', async () => {
        const { gespeichert } = oeffne({ belege: [barBon(1)] });
        fireEvent.click(await knopf('Angaben bearbeiten'));
        const netto = screen.getByLabelText('Netto');
        fireEvent.change(netto, { target: { value: '16,812' } });
        expect(await knopf('Zwischenspeichern')).toBeDisabled();
        expect(netto).toHaveAccessibleDescription(/Netto/);
        fireEvent.click(await knopf('Angaben zuklappen'));
        expect(screen.getByLabelText('Netto')).toHaveValue('16,812');
        expect(gespeichert).toHaveLength(0);
    });
});

describe('Beleg bearbeiten', () => {
    const geprueft = (teil: Partial<Beleg> = {}) => barBon(9, { status: 'VALIDIERT', sachkontoId: 4, vorschlagSachkonto: null, ...teil });

    it('verlangt bei geprüften Belegen alle Angaben und bietet kein Zwischenspeichern an', async () => {
        const { gespeichert } = oeffne({ belege: [geprueft({ sachkontoId: null })], einzeln: 9 });
        expect(await folge()).toBe('Bar bezahlt: Wähl noch aus, wofür das war.');
        expect(screen.queryByRole('button', { name: 'Zwischenspeichern' })).toBeNull();
        expect(await knopf('Speichern')).toBeDisabled();
        fireEvent.keyDown(screen.getByRole('group', { name: 'Beleg prüfen' }), { key: 'Enter' });
        expect(gespeichert).toHaveLength(0);
    });

    it('speichert einen geprüften Beleg und schließt', async () => {
        const { gespeichert, onClose, onGeaendert } = oeffne({ belege: [geprueft()], einzeln: 9 });
        fireEvent.click(await knopf('Angaben bearbeiten'));
        fireEvent.change(screen.getByLabelText('Beschreibung'), { target: { value: 'Dübel' } });
        fireEvent.click(await knopf('Speichern'));
        await waitFor(() => expect(onClose).toHaveBeenCalled());
        expect(gespeichert[0].anfrage).toMatchObject({ status: 'VALIDIERT', beschreibung: 'Dübel' });
        expect(onGeaendert).toHaveBeenCalled();
    });

    it('meldet bei fest gebuchten Belegen nur Konto und Notiz', async () => {
        const { gespeichert } = oeffne({ belege: [geprueft({ festgeschrieben: true })], einzeln: 9 });
        fireEvent.click(await knopf('Angaben ansehen'));
        expect(screen.getByLabelText('Betrag')).toBeDisabled();
        fireEvent.change(screen.getByLabelText('Notiz'), { target: { value: 'nachgetragen' } });
        fireEvent.click(await knopf('Speichern'));
        expect(await screen.findByText('Konto und Notiz gespeichert.')).toBeVisible();
        expect(gespeichert[0].anfrage).toMatchObject({ notiz: 'nachgetragen' });
        expect(gespeichert[0].anfrage).not.toHaveProperty('status');
    });

    it('bleibt mit allen Eingaben offen, wenn der Server ablehnt', async () => {
        const { onClose } = oeffne({ belege: [geprueft()], einzeln: 9, antwort: () => json({ message: 'Geht gerade nicht.' }, 409) });
        fireEvent.click(await knopf('Angaben bearbeiten'));
        fireEvent.change(screen.getByLabelText('Beschreibung'), { target: { value: 'Dübel' } });
        fireEvent.click(await knopf('Speichern'));
        expect(await screen.findByText('Geht gerade nicht.')).toBeVisible();
        expect(screen.getByLabelText('Beschreibung')).toHaveValue('Dübel');
        expect(onClose).not.toHaveBeenCalled();
    });
});
