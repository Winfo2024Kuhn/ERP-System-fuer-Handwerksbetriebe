import { act, render, screen, fireEvent, waitFor, within } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import { BereichProbe } from '../testHilfen';
import { BerechtigungenSection } from './BerechtigungenSection';
const { toast } = vi.hoisted(() => ({ toast: { error: vi.fn(), success: vi.fn() } }));
vi.mock('../../ui/toast', () => ({ useToast: () => toast }));
// Die Postfach-Karte hat eigene Tests (berechtigungen/PostfachSichtbarkeitKarte.test.tsx).
vi.mock('./berechtigungen/PostfachSichtbarkeitKarte', () => ({
    PostfachSichtbarkeitKarte: () => <div data-testid="postfach-karte" />,
}));
// Ebenso die Karte „Abteilungen“ (berechtigungen/AbteilungenVerwaltenKarte.test.tsx) – hier zählt nur, dass sie das erste Thema ist und nach Änderungen alles nachlädt.
const { abteilungGeaendert } = vi.hoisted(() => ({ abteilungGeaendert: { aufruf: () => {} } }));
vi.mock('./berechtigungen/AbteilungenVerwaltenKarte', () => ({
    AbteilungenVerwaltenKarte: ({ onGeaendert }: { onGeaendert: () => void }) => {
        abteilungGeaendert.aufruf = onGeaendert;
        return <div data-testid="abteilungen-karte" />;
    },
}));
const fetchMock = vi.fn();
beforeEach(() => { vi.clearAllMocks(); vi.stubGlobal('fetch', fetchMock); });
const zeige = (thema?: string) => render(<BereichProbe Bereich={BerechtigungenSection} thema={thema} />);
/** Ändert irgendein anderes Recht, damit es etwas zu speichern gibt. */
const aendereAnderes = () => fireEvent.click(screen.getByRole('checkbox', { name: /Kunde hat angenommen/ }));
const abteilung = { abteilungId: 1, abteilungName: 'Testabteilung', berechtigungen: [], darfFreigabeAnnahmePushen: false };
it('kennt kein Abschlussrecht mehr: kein Haken, und auch ein alter Wert vom Server geht nicht zurück', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfMonatAbschliessen: true }] });
    zeige('abteilung-1');
    await screen.findByRole('checkbox', { name: /Zeiterfassung im Menü sehen/ });
    expect(screen.queryByRole('checkbox', { name: /Monate abschließen/ })).not.toBeInTheDocument();
    aendereAnderes();
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    const gesendet = JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body);
    expect(gesendet).toMatchObject({ darfFreigabeAnnahmePushen: true, berechtigungen: [] });
    expect(gesendet).not.toHaveProperty('darfMonatAbschliessen');
});
it('zeigt 403 beim Speichern und meldet keinen Erfolg', async () => {
    fetchMock.mockImplementation(async (_url, init) => init?.method === 'PUT' ? { ok: false, status: 403 } : { ok: true, json: async () => [abteilung] });
    zeige('abteilung-1');
    await screen.findByRole('button', { name: 'Speichern' });
    aendereAnderes();
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Nur Administratoren dürfen Berechtigungen ändern.'));
    expect(toast.success).not.toHaveBeenCalled();
});
it('unterscheidet Ladefehler von einer leeren Abteilungsliste', async () => {
    fetchMock.mockResolvedValue({ ok: false }); zeige('abteilung-1');
    expect(await screen.findByRole('alert')).toHaveTextContent('Berechtigungen konnten nicht geladen werden.');
    expect(screen.queryByText(/Noch keine Abteilungen\./)).not.toBeInTheDocument();
});
it('speichert das Recht "Anrufe & Anrufbeantworter" wie die übrigen Rechte', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfTelefonSehen: undefined }] });
    zeige('abteilung-1');
    const checkbox = await screen.findByRole('checkbox', { name: /Anrufe & Anrufbeantworter/ });
    expect(checkbox).not.toBeChecked();
    expect(screen.getByText(/hört Nachrichten auf dem Anrufbeantworter ab und bekommt bei Anrufen das Anruf-Fenster/)).toBeInTheDocument();
    fireEvent.click(checkbox);
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body)).toMatchObject({ darfTelefonSehen: true, darfFreigabeAnnahmePushen: false });
});
it('zeigt Dokumenttypen in Klartext und koppelt Scannen an Sehen', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, berechtigungen: [{ typ: 'GUTSCHRIFT', darfSehen: false, darfScannen: false }] }] });
    zeige('abteilung-1');
    const scannen = await screen.findByRole('checkbox', { name: 'Gutschrift scannen' });
    expect(screen.queryByText('GUTSCHRIFT')).not.toBeInTheDocument();
    fireEvent.click(scannen);
    expect(screen.getByRole('checkbox', { name: 'Gutschrift sehen' })).toBeChecked();
});
it('erklärt am Haken „Scannen“, was in der Handy-App passiert', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [abteilung] });
    zeige('abteilung-1');
    fireEvent.click(await screen.findByRole('button', { name: /Dokumente scannen/ }));
    expect(await screen.findByText(/Andere Arten\s+nimmt das Programm nicht an/)).toBeInTheDocument();
});
it('lädt das Häkchen für Webseiten-Anfragen und speichert es mit', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfWebseitenAnfragenPushen: true }] });
    zeige('abteilung-1');
    const push = await screen.findByRole('checkbox', { name: /Neue Anfrage über Webseite/ });
    expect(push).toBeChecked();
    fireEvent.click(push);
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body)).toMatchObject({ darfWebseitenAnfragenPushen: false });
});
it('zeigt den Typ BELEG als Klartext', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, berechtigungen: [{ typ: 'BELEG', darfSehen: true, darfScannen: false }] }] });
    zeige('abteilung-1');
    expect(await screen.findByRole('checkbox', { name: 'Belege (Kasse, Bank) sehen' })).toBeChecked();
    expect(screen.queryByText('BELEG')).not.toBeInTheDocument();
});
it('öffnet zuerst „Abteilungen“ und lässt die Postfächer auch bedienen, während die Rechte noch laden', async () => {
    fetchMock.mockReturnValue(new Promise(() => {}));
    zeige();
    expect(screen.getByTestId('abteilungen-karte')).toBeInTheDocument();
    expect(screen.getAllByRole('link').map((l) => l.getAttribute('href'))).toEqual(['#berechtigungen/abteilungen', '#berechtigungen/rechte', '#berechtigungen/postfaecher']);
    fireEvent.click(screen.getByRole('link', { name: /^E-Mail-Postfächer/ }));
    expect(screen.getByTestId('postfach-karte')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('link', { name: /^Rechte/ }));
    expect(screen.getByText(/Lade Einstellungen/)).toBeInTheDocument();
});
it('lädt den Haken "Zeiterfassung im Menü sehen" und speichert ihn über den bestehenden PUT', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfZeiterfassungSehen: true }] });
    zeige('abteilung-1');
    const haken = await screen.findByRole('checkbox', { name: /Zeiterfassung im Menü sehen/ });
    expect(haken).toBeChecked();
    fireEvent.click(haken);
    expect(haken).not.toBeChecked();
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    const put = fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')!;
    expect(put[0]).toBe('/api/abteilungen/1/berechtigungen');
    expect(JSON.parse(put[1].body)).toMatchObject({ darfZeiterfassungSehen: false, darfFreigabeAnnahmePushen: false });
});
it('setzt den Haken "Zeiterfassung im Menü sehen" und schickt ihn mit', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfZeiterfassungSehen: false }] });
    zeige('abteilung-1');
    const haken = await screen.findByRole('checkbox', { name: /Zeiterfassung im Menü sehen/ });
    expect(haken).not.toBeChecked();
    fireEvent.click(haken);
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body)).toMatchObject({ darfZeiterfassungSehen: true });
});
it('erklärt "Zeiterfassung im Menü sehen" im Info-Popover, ohne den Haken zu verändern', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfZeiterfassungSehen: true }] });
    zeige('abteilung-1');
    const haken = await screen.findByRole('checkbox', { name: /Zeiterfassung im Menü sehen/ });
    fireEvent.click(screen.getByRole('button', { name: 'Mehr zu: Zeiterfassung im Menü sehen' }));
    const info = await screen.findByRole('dialog', { name: 'Zeiterfassung im Menü sehen' });
    expect(within(info).getByText('Was passiert im Hintergrund?')).toBeInTheDocument();
    expect(within(info).getByText('Was bewirkt das?')).toBeInTheDocument();
    expect(within(info).getByText(/Administratoren und die Geschäftsführung sehen ihn immer\. Gehört ein Mitarbeiter zu mehreren Abteilungen, reicht ein Haken/)).toBeInTheDocument();
    expect(within(info).getByText(/Die Seiten „Monatsabschluss“, „Report Centre“, „Zeitkonten“, „Feiertage“ und „Lange Krankheit“ sehen nur Administratoren/)).toBeInTheDocument();
    expect(within(info).getByText(/Urlaubsanträge anderer Mitarbeiter an diesen Zugang auch nicht mehr heraus/)).toBeInTheDocument();
    expect(within(info).getByText(/kranke Kollegen nur als „Abwesend“/)).toBeInTheDocument();
    expect(within(info).getByText(/Den eigenen Urlaub beantragt am PC jeder unter „Urlaubsanträge“, auch ohne Haken\. Die Handy-App bleibt unberührt\. Ein PC-Zugang ohne verknüpften Mitarbeiter sieht den Bereich nur als Administrator/)).toBeInTheDocument();
    expect(haken).toBeChecked();
});
it('lädt das Recht "Aufschläge ändern", erklärt es im Info-Popover und speichert es mit', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfAufschlaegeAendern: undefined }] });
    zeige('abteilung-1');
    const checkbox = await screen.findByRole('checkbox', { name: /Aufschläge ändern/ });
    expect(checkbox).not.toBeChecked();
    expect(screen.getByText(/den Aufschlag für alle Artikel und für ganze Artikelkategorien einstellen/)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Mehr zu: Aufschläge ändern/ }));
    expect(await screen.findByText(/Der Aufschlag direkt am Artikel kann weiterhin jeder Benutzer/)).toBeVisible();
    expect(checkbox).not.toBeChecked();

    fireEvent.click(checkbox);
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body)).toMatchObject({ darfAufschlaegeAendern: true, darfFreigabeAnnahmePushen: false });
});
it('ein schon gesetztes Recht "Aufschläge ändern" bleibt beim Speichern erhalten', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfAufschlaegeAendern: true }] });
    zeige('abteilung-1');
    expect(await screen.findByRole('checkbox', { name: /Aufschläge ändern/ })).toBeChecked();
    aendereAnderes();
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body)).toMatchObject({ darfAufschlaegeAendern: true });
});
it('lädt das Recht "Kostenstellen verwalten", erklärt es im Info-Popover und speichert es mit', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfAufschlaegeAendern: true, darfKostenstellenVerwalten: undefined }] });
    zeige('abteilung-1');
    const checkbox = await screen.findByRole('checkbox', { name: /Kostenstellen verwalten/ });
    expect(checkbox).not.toBeChecked();

    fireEvent.click(screen.getByRole('button', { name: /Mehr zu: Kostenstellen verwalten/ }));
    expect(await screen.findByText(/Buchungen, die schon einer Kostenstelle zugeordnet sind, ändern sich dadurch nicht/)).toBeVisible();

    fireEvent.click(checkbox);
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body))
        .toMatchObject({ darfKostenstellenVerwalten: true, darfAufschlaegeAendern: true });
});
it('ein schon gesetztes Recht "Kostenstellen verwalten" bleibt beim Speichern erhalten', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfKostenstellenVerwalten: true }] });
    zeige('abteilung-1');
    expect(await screen.findByRole('checkbox', { name: /Kostenstellen verwalten/ })).toBeChecked();
    aendereAnderes();
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body))
        .toMatchObject({ darfKostenstellenVerwalten: true, darfAufschlaegeAendern: false });
});
it('verweist bei leerer Liste auf das Thema „Abteilungen“ statt auf die Arbeitsgänge', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [] });
    zeige('rechte');
    expect(await screen.findByText(/Noch keine Abteilungen\. Füg unter „Abteilungen“ die erste hinzu/)).toBeInTheDocument();
    expect(screen.queryByText(/Arbeitsgänge/)).not.toBeInTheDocument();
});
it('lädt nach einer Änderung an den Abteilungen leise nach: neuer Eintrag und neuer Name stehen sofort im Verzeichnis', async () => {
    let liste: unknown[] = [abteilung];
    fetchMock.mockImplementation(async (url: string) => ({ ok: true, json: async () => (url === '/api/postfaecher' ? [] : liste) }));
    zeige();
    expect(await screen.findByRole('link', { name: /^Testabteilung/ })).toBeInTheDocument();
    const postfachAufrufe = () => fetchMock.mock.calls.filter(([url]) => url === '/api/postfaecher').length;
    expect(postfachAufrufe()).toBe(1);

    liste = [{ ...abteilung, abteilungName: 'Werkstatt' }, { ...abteilung, abteilungId: 2, abteilungName: 'Montage' }];
    act(() => abteilungGeaendert.aufruf());

    expect(await screen.findByRole('link', { name: /^Montage/ })).toHaveAttribute('href', '#berechtigungen/abteilung-2');
    expect(screen.getByRole('link', { name: /^Werkstatt/ })).toHaveAttribute('href', '#berechtigungen/abteilung-1');
    expect(screen.queryByRole('link', { name: /^Testabteilung/ })).not.toBeInTheDocument();
    expect(screen.getByTestId('abteilungen-karte')).toBeInTheDocument();
    // Auch die Postfächer: Eine gelöschte Abteilung darf dort nicht mehr als Freigabe stehen.
    expect(postfachAufrufe()).toBe(2);

    // Gelöschte Abteilungen verschwinden.
    liste = [{ ...abteilung, abteilungId: 2, abteilungName: 'Montage' }];
    act(() => abteilungGeaendert.aufruf());
    await waitFor(() => expect(screen.queryByRole('link', { name: /^Werkstatt/ })).not.toBeInTheDocument());
});
it('zeigt genau eine Abteilung und behält den gespeicherten Stand beim Wechsel', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [abteilung, { ...abteilung, abteilungId: 2, abteilungName: 'Montage' }] });
    zeige('abteilung-1');
    expect(await screen.findByRole('heading', { name: 'Testabteilung' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Montage' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
    aendereAnderes();
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    expect(await screen.findByText('Alles gespeichert')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /^Testabteilung/ })).toHaveTextContent('1 Recht');

    fireEvent.click(screen.getByRole('link', { name: /^Montage/ }));
    expect(screen.getByRole('checkbox', { name: /Kunde hat angenommen/ })).not.toBeChecked();
    fireEvent.click(screen.getByRole('link', { name: /^Testabteilung/ }));
    expect(screen.getByRole('checkbox', { name: /Kunde hat angenommen/ })).toBeChecked();
});
it('lässt neue Rechte einer Abteilung stehen, wenn die Antwort zu einer anderen später kommt', async () => {
    const offen = new Map<string, () => void>();
    fetchMock.mockImplementation((url: string, init?: RequestInit) => (init?.method === 'PUT'
        ? new Promise((resolve) => { offen.set(url, () => resolve({ ok: true, json: async () => ({}) })); })
        : Promise.resolve({ ok: true, json: async () => (url === '/api/postfaecher' ? [] : [abteilung, { ...abteilung, abteilungId: 2, abteilungName: 'Montage' }]) })));
    zeige('abteilung-1');
    const aendereUndSpeichere = async () => {
        await screen.findByRole('checkbox', { name: /Kunde hat angenommen/ });
        aendereAnderes();
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    };
    await aendereUndSpeichere();
    fireEvent.click(screen.getByRole('link', { name: /^Montage/ }));
    await aendereUndSpeichere();
    await act(async () => offen.get('/api/abteilungen/2/berechtigungen')!());
    await act(async () => offen.get('/api/abteilungen/1/berechtigungen')!());
    expect(screen.getByRole('link', { name: /^Testabteilung/ })).toHaveTextContent('1 Recht');
    expect(screen.getByRole('link', { name: /^Montage/ })).toHaveTextContent('1 Recht');
});
it('lädt den Haken „Darf „Finanzen & Controlling“ sehen“, speichert ihn mit und erklärt ihn', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfFinanzenSehen: undefined }] });
    zeige('abteilung-1');
    const haken = await screen.findByRole('checkbox', { name: /Darf „Finanzen & Controlling“ sehen/ });
    expect(haken).not.toBeChecked();

    fireEvent.click(screen.getByRole('button', { name: 'Mehr zu: Darf „Finanzen & Controlling“ sehen' }));
    const info = await screen.findByRole('dialog', { name: 'Darf „Finanzen & Controlling“ sehen' });
    expect(within(info).getByText(/verschwindet der ganze Bereich Finanzen & Controlling \(Offene Posten, Rechnungen, Belege & Kasse, Mietabrechnung, Erfolgsanalyse, Kostenstellen\)/)).toBeInTheDocument();
    expect(within(info).getByText(/Lohnbeträge sehen trotzdem nur Admins, der Geschäftsführer und Abteilungen mit „Darf Löhne & Lohnabrechnungen sehen“\. Rechnungen im Projekt bleiben für alle sichtbar wie bisher\./)).toBeInTheDocument();

    fireEvent.click(haken);
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body)).toMatchObject({ darfFinanzenSehen: true });
});
it('lädt den Haken „Darf Löhne & Lohnabrechnungen sehen“, speichert ihn mit und erklärt ihn', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfLohnSehen: true }] });
    zeige('abteilung-1');
    const haken = await screen.findByRole('checkbox', { name: /Darf Löhne & Lohnabrechnungen sehen/ });
    expect(haken).toBeChecked();

    fireEvent.click(screen.getByRole('button', { name: 'Mehr zu: Darf Löhne & Lohnabrechnungen sehen' }));
    const info = await screen.findByRole('dialog', { name: 'Darf Löhne & Lohnabrechnungen sehen' });
    expect(within(info).getByText(/sehen Löhne: Lohnabrechnungen, Stundenlöhne und Monatslöhne in den Mitarbeiter-Stammdaten und die Lohnkosten in der Erfolgsanalyse, auch ohne Admin zu sein\./)).toBeInTheDocument();
    expect(within(info).getByText(/^Ändern können Löhne und Lohnabrechnungen nur Admins\. Admins und der Geschäftsführer sehen Löhne immer\. In der Handy-App sind Löhne nie sichtbar\.$/)).toBeInTheDocument();

    fireEvent.click(haken);
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body)).toMatchObject({ darfLohnSehen: false });
});

it('erklärt bei den Eingangsrechnungen, wer genehmigen und wer nur überweisen darf', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [abteilung] });
    zeige('abteilung-1');
    expect(await screen.findByText('Sieht alle Eingangsrechnungen, kann sie genehmigen und überweisen.')).toBeInTheDocument();
    expect(screen.getByText('Sieht nur schon genehmigte Eingangsrechnungen und kann sie überweisen und als bezahlt markieren (Buchhaltung).')).toBeInTheDocument();
});
