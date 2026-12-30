import { useState } from 'react';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { vergissDokumentPositionen } from './dokumentPositionen';
import { aktionenAttrappe as aktionen, VIELE_BELEGE } from './ketteBeispiele.testdaten';
import type { DokumentenKette, KetteDokument } from './ketteTypen';
import type { RechnungsVorschlag } from './rechnungsVorschlag';
import { BestellungsAnsicht } from './BestellungsAnsicht';
import type { BestellungAmOrt } from './umfeld';
import type { Ansicht } from './useAnsicht';

const HEUTE = new Date(2026, 9, 5);

function dok(id: number, typ: KetteDokument['typ'], nummer: string, datum: string | null, extra: Partial<KetteDokument> = {}): KetteDokument {
    return {
        id, typ, dokumentNummer: nummer, dokumentDatum: datum, betragBrutto: null, betragNetto: null, liefertermin: null,
        dateiname: `${nummer}.pdf`, pdfUrl: `/pdf/${nummer}`, positionenAnzahl: 4, bezahlt: false, ...extra,
    };
}
const AB = dok(1, 'AUFTRAGSBESTAETIGUNG', 'AB-1', '2026-09-20', { betragBrutto: 1190 });
const LS = dok(2, 'LIEFERSCHEIN', 'LS-1', '2026-09-28');
const VORSCHLAG: RechnungsVorschlag = {
    rechnung: dok(9, 'RECHNUNG', 'RE-4711', '2026-10-01', { betragBrutto: 1190, positionenAnzahl: 1 }), lieferantName: 'Muster Stahl GmbH',
    bestellDokumentId: 2, bestellDokumentTyp: 'LIEFERSCHEIN', bestellDokumentNummer: 'LS-1', trefferquote: 88, sicher: true, eindeutig: true,
    gruende: ['Gleicher Lieferant', 'Gleicher Betrag', 'Gleiche Mengen', '3 Tage danach'],
};
const kette = (extra: Partial<DokumentenKette> = {}): DokumentenKette => ({
    id: '1', lieferantId: 1, lieferantName: 'Muster Stahl GmbH', dokumente: [AB, LS], verbindungen: [{ vonId: 2, zuId: 1 }],
    rechnungsVorschlag: null, abschluesse: [], ...extra,
});

/** Seite im Kleinen: hält nur, welche Bestellungen offen sind. */
function Huelle({ a, ansicht, beschaeftigt, mitFundort, eintraege }: { a: ReturnType<typeof aktionen>; ansicht: Ansicht; beschaeftigt: boolean; mitFundort?: boolean; eintraege: BestellungAmOrt[] }) {
    const [offen, setOffen] = useState<ReadonlySet<string>>(new Set());
    return (
        <ToastProvider>
            <BestellungsAnsicht name="Bestellungen" eintraege={eintraege} heute={HEUTE} aktionen={a} beschaeftigt={new Set(beschaeftigt ? ['1'] : [])} mitFundort={mitFundort}
                ansicht={ansicht} onAnsicht={() => {}} offen={offen} onAufklappen={id => setOffen(o => new Set(o.has(id) ? [...o].filter(x => x !== id) : [...o, id]))} />
        </ToastProvider>
    );
}
interface Vorgabe { kette?: DokumentenKette; ort?: BestellungAmOrt['ort']; mitFundort?: boolean; beschaeftigt?: boolean }

const oeffneMenue = async () => {
    const knopf = screen.getByRole('button', { name: 'Weitere Aktionen für Muster Stahl GmbH' });
    await userEvent.click(knopf);
    return screen.findByRole('menu');
};
const eintraege = (menue: HTMLElement) => within(menue).getAllByRole('menuitem').map(e => e.textContent);

describe.each<Ansicht>(['karten', 'liste'])('Bestellung als %s', ansicht => {
    const rendern = ({ kette: k = kette(), ort = 'bestellt', mitFundort, beschaeftigt = false }: Vorgabe, a: ReturnType<typeof aktionen>) =>
        <Huelle a={a} ansicht={ansicht} beschaeftigt={beschaeftigt} mitFundort={mitFundort} eintraege={[{ kette: k, ort }]} />;
    const zeige = (vorgabe: Vorgabe = {}) => {
        const a = aktionen();
        render(rendern(vorgabe, a));
        return a;
    };
    const klappeAuf = async (name = /Beleg|Mehr anzeigen/) => userEvent.click(screen.getByRole('button', { name }));
    const belege = () => screen.getByRole('group', { name: 'Belege der Bestellung' });
    const eintraegeIn = (gruppe: string) => within(within(belege()).getByRole('list', { name: gruppe })).getAllByRole('listitem').filter(z => z.dataset.belegId);

    beforeEach(() => {
        vergissDokumentPositionen();
        vi.stubGlobal('fetch', vi.fn(async () => ({ ok: true, json: async () => ({ positionen: [{ id: 1, positionNr: 1, bezeichnung: 'Flachstahl 50x5' }] }) }) as Response));
    });
    afterEach(() => vi.unstubAllGlobals());

    it('zugeklappt: Lieferant, letzte Bewegung, Betrag und woher er stammt', () => {
        zeige();
        expect(screen.getByRole(ansicht === 'karten' ? 'heading' : 'rowheader', { name: /^Muster Stahl GmbH/ })).toBeInTheDocument();
        expect(screen.getByText('Letzte Bewegung vor 7 Tagen')).toBeInTheDocument();
        expect(screen.getByText('1.190,00 €')).toBeInTheDocument();
        expect(screen.getByText('laut AB')).toBeInTheDocument();
        expect(screen.queryByRole('group', { name: 'Belege der Bestellung' })).not.toBeInTheDocument();
        expect(fetch).not.toHaveBeenCalled();
    });

    it('Liefertermin und Stand der Rechnung stehen immer da, auch wenn eine Rechnung gefunden ist', () => {
        zeige({ kette: kette({ dokumente: [{ ...AB, liefertermin: '2026-10-15' }], rechnungsVorschlag: VORSCHLAG }) });
        expect(screen.getByText('Do, 15.10.2026')).toBeInTheDocument();
        expect(screen.getByText(/in 10 Tagen/)).toBeInTheDocument();
        expect(screen.getByText('passt sicher')).toBeInTheDocument();
    });

    it('überfällig steht als Text da; alte Bestellungen sagen, seit wann die Rechnung fehlt', () => {
        zeige({ kette: kette({ dokumente: [{ ...AB, dokumentDatum: '2026-07-01', liefertermin: '2026-07-10' }] }) });
        expect(screen.getByText(/87 Tage überfällig/)).toBeInTheDocument();
        expect(screen.getByText(/^Fehlt seit \d+ Wochen$|^Fehlt seit \d+ Monaten$/)).toBeInTheDocument();
    });

    it('geliefert mit offener Reklamation: steht zugeklappt da, aufgeklappt führt ein Link zur Lieferung', async () => {
        render(<MemoryRouter>{rendern({ kette: kette({ dokumente: [AB, { ...LS, lieferungStand: 'REKLAMATION_OFFEN' }] }) }, aktionen())}</MemoryRouter>);
        expect(screen.getByText('Reklamation offen')).toBeInTheDocument();
        await klappeAuf();
        const eintrag = eintraegeIn('Lieferscheine (1)')[0];
        expect(within(eintrag).getByText('Reklamation offen')).toBeInTheDocument();
        expect(within(eintrag).getByRole('link', { name: 'Lieferung ansehen (Lieferschein LS-1)' })).toHaveAttribute('href', `/bestellungen?tab=wareneingang&lieferung=${LS.id}`);
    });

    it('Lieferschein ohne Stand: kein Schild und kein Link', async () => {
        zeige({ kette: kette({ dokumente: [AB, LS] }) });
        await klappeAuf();
        expect(screen.queryByRole('link', { name: /Lieferung ansehen/ })).not.toBeInTheDocument();
    });

    it('Lieferung nur bei „Bestellt“ und in der Suche', () => {
        const zuordnen = kette({ dokumente: [LS, dok(5, 'RECHNUNG', 'RE-1', '2026-09-20')] });
        const a = aktionen();
        const { rerender } = render(rendern({ ort: 'zuordnen', kette: zuordnen }, a));
        expect(screen.queryByText('28.09.2026')).not.toBeInTheDocument();
        rerender(rendern({ ort: 'zuordnen', kette: zuordnen, mitFundort: true }, a));
        expect(screen.getByText('28.09.2026')).toBeInTheDocument();
    });

    it('die Belegnummer öffnet das PDF; zwei gleicher Art stehen beide da; ohne PDF nur Text', async () => {
        const ls2 = dok(3, 'LIEFERSCHEIN', 'LS-2', '2026-09-29');
        const a = zeige({ kette: kette({ dokumente: [{ ...AB, pdfUrl: null }, LS, ls2] }) });
        await userEvent.click(screen.getByRole('button', { name: 'Lieferschein LS-2 öffnen' }));
        expect(a.oeffnePdf).toHaveBeenCalledWith(ls2);
        expect(screen.getByRole('button', { name: 'Lieferschein LS-1 öffnen' })).toBeInTheDocument();
        expect(screen.getByText('AB-1')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /AB-1 öffnen/ })).not.toBeInTheDocument();
    });

    it('drei Angebote, zwei ABs, drei Lieferscheine, zwei Rechnungen: „+2“ klappt auf, die alte AB steht unter der neuen', async () => {
        zeige({ kette: VIELE_BELEGE, ort: 'zuordnen', mitFundort: true });
        expect(screen.getByText('1.190,00 €')).toBeInTheDocument();
        expect(screen.getByText('laut 2 Rechnungen')).toBeInTheDocument();
        expect(screen.getByText('30.09.2026')).toBeInTheDocument();
        expect(screen.getByText(/3 Lieferscheine/)).toBeInTheDocument();
        if (ansicht === 'karten') {
            expect(screen.getByRole('button', { name: '2 weitere Angebote anzeigen' })).toHaveTextContent('+2');
            const plus = screen.getByRole('button', { name: '2 weitere Lieferscheine anzeigen' });
            expect(plus).toHaveAttribute('aria-expanded', 'false');
            expect(plus).not.toHaveAttribute('aria-controls');
            await userEvent.click(plus);
            expect(plus).toHaveAttribute('aria-expanded', 'true');
            expect(plus).toHaveAccessibleName('Bestellung zuklappen');
            expect(plus).toHaveAttribute('aria-controls', belege().id);
        } else {
            await userEvent.click(screen.getByRole('button', { name: /^10 Belege, \d+ Artikel/ }));
        }
        expect(within(belege()).getAllByRole('list').map(l => l.getAttribute('aria-labelledby')).filter(Boolean)).toHaveLength(4);
        for (const titel of ['Angebote (3)', 'Auftragsbestätigungen (2)', 'Lieferscheine (3)', 'Rechnungen (2)']) expect(within(belege()).getByText(titel)).toBeInTheDocument();
        const [neu, alt] = eintraegeIn('Auftragsbestätigungen (2)');
        expect(neu).toHaveTextContent('04.09.2026');
        expect(neu).not.toHaveTextContent('Alte Version');
        expect(alt).toHaveTextContent('Alte Version');
        expect(alt).toHaveTextContent('Liefertermin 15.09.2026');
        expect(within(alt).getByRole('button', { name: /^Auftragsbestätigung AB-1/ })).toBeEnabled();
        expect(within(alt).getByRole('button', { name: /^4 Artikel von/ })).toBeInTheDocument();
    });

    it('Gutschrift mindert den Betrag, ist als solche erkennbar und nennt ihre Rechnung', async () => {
        const dokumente = [dok(5, 'RECHNUNG', 'RE-1', '2026-09-20', { betragBrutto: 1000 }), dok(6, 'RECHNUNG', 'RE-2', '2026-09-21', { betragBrutto: 200 }), dok(7, 'GUTSCHRIFT', 'GS-1', '2026-09-25', { betragBrutto: 100 })];
        zeige({ ort: 'zuordnen', kette: kette({ dokumente, verbindungen: [{ vonId: 7, zuId: 5 }, { vonId: 6, zuId: 5 }] }) });
        expect(screen.getByText('1.100,00 €')).toBeInTheDocument();
        expect(screen.getByText('laut 2 Rechnungen, 1 Gutschrift')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Gutschrift GS-1 öffnen' })).toHaveTextContent('Gutschrift');
        await userEvent.click(screen.getByRole('button', { name: '1 weitere Rechnung anzeigen' }));
        expect(eintraegeIn('Gutschriften (1)')[0]).toHaveTextContent(/-100,00\s€ · zu Rechnung RE-1/);
    });

    it('eine Lieferung kommt, eine fehlt: beides steht zugeklappt da; ohne Betrag steht „Betrag unbekannt“', () => {
        const ab = (id: number, liefertermin: string) => dok(id, 'AUFTRAGSBESTAETIGUNG', `AB-${id}`, '2026-09-20', { liefertermin });
        zeige({ kette: kette({ dokumente: [ab(1, '2026-10-22'), ab(2, '2026-10-01')], verbindungen: [] }) });
        expect(screen.getByText('Do, 22.10.2026')).toBeInTheDocument();
        expect(screen.getByText('1 Lieferung fehlt seit 01.10.2026')).toHaveClass('text-amber-800');
        expect(screen.getByText('Betrag unbekannt')).toHaveClass('text-slate-500');
    });

    it('Rechnung ohne Betrag: Die Summe tut nicht so, als wäre sie vollständig', () => {
        zeige({ ort: 'zuordnen', kette: kette({ dokumente: [dok(5, 'RECHNUNG', 'RE-1', '2026-09-20', { betragBrutto: 1000 }), dok(6, 'RECHNUNG', 'RE-2', '2026-09-21')] }) });
        expect(screen.getByText(/1 Betrag fehlt/)).toBeInTheDocument();
    });

    it('zwölf Lieferscheine: aufgeklappt erst fünf, dann alle', async () => {
        zeige({ kette: kette({ dokumente: Array.from({ length: 12 }, (_, i) => dok(20 + i, 'LIEFERSCHEIN', `LS-${i}`, '2026-09-20')) }) });
        await userEvent.click(screen.getByRole('button', { name: '11 weitere Lieferscheine anzeigen' }));
        expect(eintraegeIn('Lieferscheine (12)')).toHaveLength(5);
        await userEvent.click(screen.getByRole('button', { name: 'Alle 12 Lieferscheine anzeigen' }));
        expect(eintraegeIn('Lieferscheine (12)')).toHaveLength(12);
    });

    it('klappt auf: alle Belege nach Art mit vollem Namen, die Artikel des wichtigsten gleich dabei', async () => {
        const a = zeige({ kette: kette({ dokumente: [{ ...AB, liefertermin: '2026-10-20' }, { ...LS, ausgeblendet: true }] }) });
        const knopf = screen.getByRole('button', { name: /^2 Belege, 4 Artikel/ });
        expect(knopf).toHaveAttribute('aria-expanded', 'false');
        await userEvent.click(knopf);
        expect(knopf).toHaveAttribute('aria-expanded', 'true');
        const zeilen = [eintraegeIn('Lieferscheine (1)')[0], eintraegeIn('Auftragsbestätigungen (1)')[0]];
        expect(zeilen[0]).toHaveTextContent('Lieferschein LS-1');
        expect(zeilen[0]).toHaveTextContent('28.09.2026');
        expect(zeilen[0]).toHaveTextContent('abgelegt');
        expect(zeilen[1]).toHaveTextContent('Auftragsbestätigung AB-1');
        expect(zeilen[1]).toHaveTextContent('1.190,00 €');
        expect(zeilen[1]).toHaveTextContent('Liefertermin 20.10.2026');
        expect(await within(zeilen[1]).findByText('Flachstahl 50x5')).toBeInTheDocument();
        await userEvent.click(within(zeilen[0]).getByRole('button', { name: /^Lieferschein LS-1/ }));
        expect(a.oeffnePdf).toHaveBeenCalledWith(expect.objectContaining({ id: 2 }));
        await userEvent.click(within(zeilen[0]).getByRole('button', { name: '4 Artikel von Lieferschein LS-1 anzeigen' }));
        expect(await within(zeilen[0]).findByText('Flachstahl 50x5')).toBeInTheDocument();
        await userEvent.click(knopf);
        expect(screen.queryByRole('group', { name: 'Belege der Bestellung' })).not.toBeInTheDocument();
    });

    it('Artikelzahl unbekannt: „Mehr anzeigen“, geladen wird erst beim Aufklappen des Belegs', async () => {
        zeige({ kette: kette({ dokumente: [{ ...AB, positionenAnzahl: null }] }) });
        await userEvent.click(screen.getByRole('button', { name: /^Mehr anzeigen/ }));
        expect(screen.getByRole('button', { name: /^Weniger anzeigen/ })).toHaveAttribute('aria-expanded', 'true');
        expect(fetch).not.toHaveBeenCalled();
        await userEvent.click(screen.getByRole('button', { name: 'Artikel von Auftragsbestätigung AB-1 anzeigen' }));
        expect(await screen.findByText('Flachstahl 50x5')).toBeInTheDocument();
    });

    it('Rechnung gefunden: Nummer öffnet das PDF, Gründe, Betrag und Artikel stehen im aufgeklappten Teil', async () => {
        const k = kette({ rechnungsVorschlag: { ...VORSCHLAG, rechnung: { ...VORSCHLAG.rechnung, betragBrutto: 1180 } } });
        const a = zeige({ kette: k });
        await userEvent.click(screen.getByRole('button', { name: 'Rechnung RE-4711 öffnen' }));
        expect(a.oeffnePdf).toHaveBeenCalledWith(k.rechnungsVorschlag?.rechnung);
        expect(screen.queryByText('Gleicher Betrag, gleiche Mengen')).not.toBeInTheDocument();
        await klappeAuf();
        const gefunden = screen.getByRole('group', { name: 'Gefundene Rechnung' });
        expect(gefunden).toHaveTextContent('Gleicher Betrag, gleiche Mengen');
        expect(gefunden).toHaveTextContent('1.180,00 €');
        expect(document.body.textContent).not.toContain('%');
        await userEvent.click(within(gefunden).getByRole('button', { name: '1 Artikel von Rechnung RE-4711 anzeigen' }));
        expect(await within(gefunden).findByText('Flachstahl 50x5')).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Rechnung RE-4711 zuordnen' }));
        expect(a.rechnungZuordnen).toHaveBeenCalledWith(k);
    });

    it('gefüllt ist der Hauptknopf nur, wenn die Rechnung sicher passt', () => {
        const a = aktionen();
        const { rerender } = render(rendern({ kette: kette({ rechnungsVorschlag: VORSCHLAG }) }, a));
        expect(screen.getByRole('button', { name: 'Rechnung RE-4711 zuordnen' })).toHaveClass('bg-rose-600');
        rerender(rendern({ kette: kette({ rechnungsVorschlag: { ...VORSCHLAG, sicher: false } }) }, a));
        expect(screen.getByRole('button', { name: 'Rechnung RE-4711 zuordnen' })).not.toHaveClass('bg-rose-600');
    });

    it('unsicherer Vorschlag: „Bitte prüfen“, der Info-Knopf erklärt den Vergleich', async () => {
        zeige({ kette: kette({ rechnungsVorschlag: { ...VORSCHLAG, eindeutig: false } }) });
        expect(screen.getByText('bitte prüfen')).toBeInTheDocument();
        await klappeAuf();
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Rechnung gefunden' }));
        expect(await screen.findByText(/vergleicht Nummern, Betrag, Artikel und Datum/)).toBeInTheDocument();
    });

    it('das Menü hält Seltenes bereit und nennt jeden Beleg beim Abhängen', async () => {
        const a = zeige();
        expect(screen.getByRole('button', { name: 'Rechnung suchen' })).toBeInTheDocument();
        const menue = await oeffneMenue();
        expect(eintraege(menue)).toEqual(['Rechnung hochladen', 'Dokument hinzufügen', 'Neue Version festlegen', 'Beleg abhängen', 'Ablegen']);
        within(menue).getByRole('menuitem', { name: 'Beleg abhängen' }).focus();
        await userEvent.keyboard('{ArrowRight}');
        await userEvent.click(await screen.findByRole('menuitem', { name: 'Lieferschein LS-1 abhängen' }));
        expect(a.abhaengen).toHaveBeenCalledWith(expect.objectContaining({ id: '1' }), LS);
    });

    it('Menü mit Tastatur: Enter öffnet, Pfeile wandern, Escape gibt den Fokus zurück', async () => {
        const a = zeige();
        const knopf = screen.getByRole('button', { name: 'Weitere Aktionen für Muster Stahl GmbH' });
        knopf.focus();
        await userEvent.keyboard('{Enter}');
        await screen.findByRole('menu');
        await userEvent.keyboard('{Escape}');
        expect(screen.queryByRole('menu')).not.toBeInTheDocument();
        expect(knopf).toHaveFocus();
        await userEvent.keyboard('{Enter}');
        await screen.findByRole('menu');
        await userEvent.keyboard('{End}{Enter}');
        expect(a.ablegen).toHaveBeenCalledTimes(1);
    });

    it('Angebote: Angebot ansehen; im Menü nichts zur Rechnung', async () => {
        const angebot = dok(3, 'ANGEBOT', 'AN-1', '2026-09-01');
        const a = zeige({ kette: kette({ dokumente: [angebot], verbindungen: [] }), ort: 'angebote' });
        await userEvent.click(screen.getByRole('button', { name: 'Angebot ansehen' }));
        expect(a.oeffnePdf).toHaveBeenCalledWith(angebot);
        expect(eintraege(await oeffneMenue())).toEqual(['Ablegen']);
    });

    it('Rechnung zuordnen: die Zahl der offenen steht neben dem Hauptknopf', async () => {
        const k = kette({ dokumente: [AB, dok(5, 'RECHNUNG', 'RE-1', '2026-09-20'), dok(6, 'RECHNUNG', 'RE-2', '2026-09-21')], verbindungen: [{ vonId: 5, zuId: 1 }] });
        const a = zeige({ kette: k, ort: 'zuordnen' });
        expect(screen.getByText('2 von 2 Rechnungen offen')).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Projekten zuordnen' }));
        expect(a.projektZuordnen).toHaveBeenCalledWith(k);
        expect(eintraege(await oeffneMenue())).toEqual(['Dokument hinzufügen', 'Neue Version festlegen', 'Beleg abhängen', 'Ablegen']);
    });

    it('AB und Gutschrift, aber keine Rechnung: „Rechnung hochladen“ bleibt da', async () => {
        zeige({ kette: kette({ dokumente: [AB, dok(6, 'GUTSCHRIFT', 'GS-1', '2026-09-25')], verbindungen: [] }) });
        expect(eintraege(await oeffneMenue())).toContain('Rechnung hochladen');
    });

    it('Vergangene: Abschluss statt nächstem Schritt, Zurückholen nur bei Abgelegtem', async () => {
        const k = kette({ dokumente: [AB, { ...LS, ausgeblendet: true }], abschluesse: ['ABGELEGT'] });
        const a = zeige({ kette: k, ort: 'vergangene' });
        expect(screen.getByRole('group', { name: 'Abschluss' })).toHaveTextContent('Abgelegt');
        await userEvent.click(screen.getByRole('button', { name: 'Zurückholen' }));
        expect(a.zurueckholen).toHaveBeenCalledWith(k);
        expect(eintraege(await oeffneMenue())).toEqual(['Beleg abhängen']);
    });

    it('Vergangene, zugeordnet: kein Zurückholen, Dokument hinzufügen bleibt', async () => {
        zeige({ kette: kette({ dokumente: [AB, dok(5, 'RECHNUNG', 'RE-1', '2026-09-20')], verbindungen: [{ vonId: 5, zuId: 1 }], abschluesse: ['BEZAHLT', 'ZUGEORDNET'] }), ort: 'vergangene' });
        expect(screen.getByText('Bezahlt und zugeordnet')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Zurückholen' })).not.toBeInTheDocument();
        expect(eintraege(await oeffneMenue())).toEqual(['Dokument hinzufügen', 'Neue Version festlegen', 'Beleg abhängen']);
    });

    it('Vergangene, abgelegt und zugeordnet: kein Zurückholen, die Karte bliebe ohnehin dort', async () => {
        const rechnung = dok(5, 'RECHNUNG', 'RE-1', '2026-09-20', { ausgeblendet: true, zugeordnet: true });
        zeige({ kette: kette({ dokumente: [AB, rechnung], abschluesse: ['ZUGEORDNET'] }), ort: 'vergangene' });
        expect(screen.getByText('Zugeordnet')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Zurückholen' })).not.toBeInTheDocument();
    });

    it('nennt in der Suche, in welchem Tab die Karte liegt, und sperrt sich, während etwas läuft', () => {
        zeige({ mitFundort: true, beschaeftigt: true });
        expect(screen.getByText('Bestellt', { selector: '[data-fundort]' })).toBeInTheDocument();
        // kurz, damit neben dem längsten Tab-Namen nichts abgeschnitten wird
        expect(screen.getByText('vor 7 Tagen')).toHaveAttribute('title', 'Letzte Bewegung vor 7 Tagen');
        expect(screen.getByRole('button', { name: 'Rechnung suchen' })).toBeDisabled();
    });
});

describe('Fortschritt auf der Karte', () => {
    it('nennt für Screenreader, zu welchem Schritt ein Beleg da ist', () => {
        render(<Huelle a={aktionen()} ansicht="karten" beschaeftigt={false} eintraege={[{ kette: kette({ dokumente: [LS] }), ort: 'bestellt' }]} />);
        const schritte = within(screen.getByRole('list', { name: 'Fortschritt' })).getAllByRole('listitem').map(e => e.textContent);
        expect(schritte).toEqual(['Angebot (kein Beleg)', 'Bestellt (kein Beleg)', 'GeliefertLS-1', 'Rechnung (kein Beleg)']);
    });
});

describe('Liste', () => {
    it('ist eine Tabelle mit benannten Spalten; „Lieferung“ nur, wo sie etwas sagt', () => {
        const spalten = () => screen.getAllByRole('columnheader').map(z => z.textContent);
        const a = aktionen();
        const { rerender } = render(<Huelle a={a} ansicht="liste" beschaeftigt={false} eintraege={[{ kette: kette(), ort: 'bestellt' }]} />);
        expect(screen.getByRole('table', { name: 'Bestellungen' })).toBeInTheDocument();
        expect(spalten()).toEqual(['Lieferant', 'Lieferung', 'Belege', 'Betrag', 'Nächster Schritt']);
        rerender(<Huelle a={a} ansicht="liste" beschaeftigt={false} eintraege={[{ kette: kette(), ort: 'vergangene' }]} />);
        expect(spalten()).toEqual(['Lieferant', 'Belege', 'Betrag', 'Abschluss']);
    });
});
