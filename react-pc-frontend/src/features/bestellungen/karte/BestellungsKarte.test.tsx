import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import { vergissDokumentPositionen } from '../dokumentPositionen';
import type { DokumentenKette, KetteDokument } from '../ketteTypen';
import type { RechnungsVorschlag } from '../rechnungsVorschlag';
import { BestellungsKarte, type BestellungsKarteProps } from './BestellungsKarte';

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

function aktionen() {
    return {
        oeffnePdf: vi.fn(), rechnungZuordnen: vi.fn(), rechnungSuchen: vi.fn(), dokumentHinzufuegen: vi.fn(), projektZuordnen: vi.fn(),
        abhaengen: vi.fn(), ablegen: vi.fn(), zurueckholen: vi.fn(), hochgeladen: vi.fn(),
    };
}
function zeige(props: Partial<BestellungsKarteProps> = {}) {
    const a = aktionen();
    render(<ToastProvider><BestellungsKarte kette={kette()} ort="bestellt" heute={HEUTE} aktionen={a} beschaeftigt={false} {...props} /></ToastProvider>);
    return a;
}
const oeffneMenue = async () => {
    const knopf = screen.getByRole('button', { name: 'Weitere Aktionen für Muster Stahl GmbH' });
    await userEvent.click(knopf);
    return screen.findByRole('menu');
};
const eintraege = (menue: HTMLElement) => within(menue).getAllByRole('menuitem').map(e => e.textContent);

describe('BestellungsKarte', () => {
    beforeEach(() => {
        vergissDokumentPositionen();
        vi.stubGlobal('fetch', vi.fn(async () => ({ ok: true, json: async () => ({ positionen: [{ id: 1, positionNr: 1, bezeichnung: 'Flachstahl 50x5' }] }) }) as Response));
    });
    afterEach(() => vi.unstubAllGlobals());

    it('Kopf und Fortschritt: Lieferant, Alter, Betrag; farbig nur, wo ein Beleg da ist', () => {
        zeige({ kette: kette({ dokumente: [LS] }) });
        expect(screen.getByRole('heading', { level: 3, name: 'Muster Stahl GmbH' })).toHaveAttribute('title', 'Muster Stahl GmbH');
        expect(screen.getByText('Letzte Bewegung vor 7 Tagen')).toBeInTheDocument();
        const schritte = within(screen.getByRole('list', { name: 'Fortschritt' })).getAllByRole('listitem').map(s => s.textContent);
        expect(schritte).toEqual(['Angebot (kein Beleg)', 'Bestellt (kein Beleg)', 'Geliefert (Beleg da)', 'Rechnung (kein Beleg)']);
    });

    it('zeigt höchstens zwei Belege, neuester oben, den Rest auf Wunsch', async () => {
        zeige({ kette: kette({ dokumente: [dok(3, 'ANGEBOT', 'AN-1', '2026-09-01'), AB, LS, dok(4, 'WERKSTOFFZEUGNIS', 'WZ-1', '2026-09-29')] }) });
        const nummern = () => within(screen.getByRole('list', { name: 'Belege der Bestellung' })).getAllByRole('button', { name: /^(Angebot|Auftrag|Liefer|Werkstoff)/ }).map(b => /[A-Z]{2}-\d/.exec(b.textContent ?? '')?.[0]);
        expect(nummern()).toEqual(['WZ-1', 'LS-1']);
        await userEvent.click(screen.getByRole('button', { name: '2 weitere Belege' }));
        expect(nummern()).toEqual(['WZ-1', 'LS-1', 'AB-1', 'AN-1']);
        await userEvent.click(screen.getByRole('button', { name: 'Weniger Belege' }));
        expect(nummern()).toHaveLength(2);
    });

    it('drei Belege: „1 weiterer Beleg“', () => {
        zeige({ kette: kette({ dokumente: [AB, LS, dok(3, 'ANGEBOT', 'AN-1', '2026-09-01')] }) });
        expect(screen.getByRole('button', { name: '1 weiterer Beleg' })).toHaveAttribute('aria-expanded', 'false');
    });

    it('öffnet einen Beleg per Klick; ohne PDF ist er gesperrt', async () => {
        const a = zeige({ kette: kette({ dokumente: [{ ...AB, pdfUrl: null }, LS] }) });
        await userEvent.click(screen.getByRole('button', { name: /^Lieferschein LS-1/ }));
        expect(a.oeffnePdf).toHaveBeenCalledWith(LS);
        expect(screen.getByRole('button', { name: /^Auftragsbestätigung AB-1/ })).toBeDisabled();
    });

    it('klappt die Artikel direkt unter dem Beleg auf, auch bei nachträglich eingeblendeten', async () => {
        zeige({ kette: kette({ dokumente: [AB, LS, dok(3, 'ANGEBOT', 'AN-1', '2026-09-01', { positionenAnzahl: null })] }) });
        await userEvent.click(screen.getByRole('button', { name: '1 weiterer Beleg' }));
        await userEvent.click(screen.getByRole('button', { name: 'Artikel von Angebot AN-1 anzeigen' }));
        const zeile = screen.getByRole('button', { name: /^Angebot AN-1/ }).closest('li') as HTMLElement;
        expect(await within(zeile).findByText('Flachstahl 50x5')).toBeInTheDocument();
    });

    it('Rechnung gefunden: was übereinstimmt, „Passt sicher“, keine Prozentzahl, Knopf ordnet zu', async () => {
        const k = kette({ rechnungsVorschlag: VORSCHLAG });
        const a = zeige({ kette: k });
        const schritt = screen.getByRole('region', { name: 'Nächster Schritt' });
        expect(schritt).toHaveTextContent('Rechnung gefunden');
        expect(schritt).toHaveTextContent('Gleicher Betrag, gleiche Mengen');
        expect(schritt).toHaveTextContent('Passt sicher');
        expect(document.body.textContent).not.toContain('%');
        await userEvent.click(within(schritt).getByRole('button', { name: /^Rechnung RE-4711/ }));
        expect(a.oeffnePdf).toHaveBeenCalledWith(VORSCHLAG.rechnung);
        await userEvent.click(within(schritt).getByRole('button', { name: '1 Artikel von Rechnung RE-4711 anzeigen' }));
        expect(await within(schritt).findByText('Flachstahl 50x5')).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Rechnung RE-4711 zuordnen' }));
        expect(a.rechnungZuordnen).toHaveBeenCalledWith(k);
    });

    it('unsicherer Vorschlag: „Bitte prüfen“, der Info-Knopf erklärt den Vergleich', async () => {
        zeige({ kette: kette({ rechnungsVorschlag: { ...VORSCHLAG, eindeutig: false } }) });
        expect(screen.getByText('Bitte prüfen')).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Rechnung gefunden' }));
        expect(await screen.findByText(/vergleicht Nummern, Betrag, Artikel und Datum/)).toBeInTheDocument();
    });

    it('das Menü hält Seltenes bereit und nennt jeden Beleg beim Abhängen', async () => {
        const a = zeige();
        expect(screen.getByRole('button', { name: 'Rechnung suchen' })).toBeInTheDocument();
        const menue = await oeffneMenue();
        expect(eintraege(menue)).toEqual(['Rechnung hochladen', 'Dokument hinzufügen', 'Beleg abhängen', 'Ablegen']);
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

    it('Rechnung zuordnen: ein Hauptknopf mit Zahl der offenen', async () => {
        const k = kette({ dokumente: [AB, dok(5, 'RECHNUNG', 'RE-1', '2026-09-20'), dok(6, 'RECHNUNG', 'RE-2', '2026-09-21')], verbindungen: [{ vonId: 5, zuId: 1 }] });
        const a = zeige({ kette: k, ort: 'zuordnen' });
        await userEvent.click(screen.getByRole('button', { name: 'Projekten zuordnen (2 offen)' }));
        expect(a.projektZuordnen).toHaveBeenCalledWith(k);
        expect(eintraege(await oeffneMenue())).toEqual(['Dokument hinzufügen', 'Beleg abhängen', 'Ablegen']);
    });

    it('AB und Gutschrift, aber keine Rechnung: „Rechnung hochladen“ bleibt da', async () => {
        zeige({ kette: kette({ dokumente: [AB, dok(6, 'GUTSCHRIFT', 'GS-1', '2026-09-25')], verbindungen: [] }) });
        expect(eintraege(await oeffneMenue())).toContain('Rechnung hochladen');
    });

    it('Vergangene: Abschluss statt nächstem Schritt, Zurückholen nur bei Abgelegtem', async () => {
        const k = kette({ dokumente: [AB, { ...LS, ausgeblendet: true }], abschluesse: ['ABGELEGT'] });
        const a = zeige({ kette: k, ort: 'vergangene' });
        expect(screen.getByRole('region', { name: 'Abschluss' })).toHaveTextContent('Abgelegt');
        await userEvent.click(screen.getByRole('button', { name: 'Zurückholen' }));
        expect(a.zurueckholen).toHaveBeenCalledWith(k);
        expect(eintraege(await oeffneMenue())).toEqual(['Beleg abhängen']);
    });

    it('Vergangene, zugeordnet: kein Zurückholen, Dokument hinzufügen bleibt', async () => {
        zeige({ kette: kette({ dokumente: [AB, dok(5, 'RECHNUNG', 'RE-1', '2026-09-20')], verbindungen: [{ vonId: 5, zuId: 1 }], abschluesse: ['BEZAHLT', 'ZUGEORDNET'] }), ort: 'vergangene' });
        expect(screen.getByText('Bezahlt und zugeordnet')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Zurückholen' })).not.toBeInTheDocument();
        expect(eintraege(await oeffneMenue())).toEqual(['Dokument hinzufügen', 'Beleg abhängen']);
    });

    it('Vergangene, abgelegt und zugeordnet: kein Zurückholen, die Karte bliebe ohnehin dort', async () => {
        const rechnung = dok(5, 'RECHNUNG', 'RE-1', '2026-09-20', { ausgeblendet: true, zugeordnet: true });
        zeige({ kette: kette({ dokumente: [AB, rechnung], abschluesse: ['ZUGEORDNET'] }), ort: 'vergangene' });
        expect(screen.getByText('Zugeordnet')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Zurückholen' })).not.toBeInTheDocument();
    });

    it('nennt in der Suche, in welchem Tab die Karte liegt, und sperrt sich, während etwas läuft', () => {
        zeige({ fundort: 'Bestellt', beschaeftigt: true });
        expect(screen.getByText('Bestellt', { selector: '[data-fundort]' })).toBeInTheDocument();
        // kurz, damit neben dem längsten Tab-Namen nichts abgeschnitten wird
        expect(screen.getByText('vor 7 Tagen')).toHaveAttribute('title', 'Letzte Bewegung vor 7 Tagen');
        expect(screen.getByRole('button', { name: 'Rechnung suchen' })).toBeDisabled();
    });
});
