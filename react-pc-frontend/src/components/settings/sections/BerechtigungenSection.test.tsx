import { act, render, screen, fireEvent, waitFor, within } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import { BerechtigungenSection } from './BerechtigungenSection';
const { toast } = vi.hoisted(() => ({ toast: { error: vi.fn(), success: vi.fn() } }));
vi.mock('../../ui/toast', () => ({ useToast: () => toast }));
// Die Postfach-Karte lädt eigenständig und hat eigene Tests (berechtigungen/PostfachSichtbarkeitKarte.test.tsx).
vi.mock('./berechtigungen/PostfachSichtbarkeitKarte', () => ({
    PostfachSichtbarkeitKarte: ({ abteilungenStand }: { abteilungenStand?: number }) => <div data-testid="postfach-karte" data-stand={abteilungenStand} />,
}));
// Ebenso die Karte „Abteilungen“ (berechtigungen/AbteilungenVerwaltenKarte.test.tsx) – hier zählt nur, dass sie oben steht und nach Änderungen nachlädt.
const { abteilungGeaendert } = vi.hoisted(() => ({ abteilungGeaendert: { aufruf: () => {} } }));
vi.mock('./berechtigungen/AbteilungenVerwaltenKarte', () => ({
    AbteilungenVerwaltenKarte: ({ onGeaendert }: { onGeaendert: () => void }) => {
        abteilungGeaendert.aufruf = onGeaendert;
        return <div data-testid="abteilungen-karte" />;
    },
}));
const fetchMock = vi.fn();
beforeEach(() => { vi.clearAllMocks(); vi.stubGlobal('fetch', fetchMock); });
const abteilung = { abteilungId: 1, abteilungName: 'Testabteilung', berechtigungen: [], darfMonatAbschliessen: false };
it('speichert das explizite Abschlussrecht mit den bisherigen Dokumentrechten', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [abteilung] });
    render(<BerechtigungenSection />);
    const checkbox = await screen.findByRole('checkbox', { name: /Monate abschließen und wieder öffnen/ });
    expect(checkbox).not.toBeChecked(); fireEvent.click(checkbox);
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body)).toMatchObject({ darfMonatAbschliessen: true, berechtigungen: [] });
});
it('zeigt 403 beim Speichern und meldet keinen Erfolg', async () => {
    fetchMock.mockImplementation(async (_url, init) => init?.method === 'PUT' ? { ok: false, status: 403 } : { ok: true, json: async () => [abteilung] });
    render(<BerechtigungenSection />);
    fireEvent.click(await screen.findByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Nur Administratoren dürfen Berechtigungen ändern.'));
    expect(toast.success).not.toHaveBeenCalled();
});
it('unterscheidet Ladefehler von einer leeren Abteilungsliste', async () => {
    fetchMock.mockResolvedValue({ ok: false }); render(<BerechtigungenSection />);
    expect(await screen.findByRole('alert')).toBeVisible();
    expect(screen.queryByText(/Noch keine Abteilungen\./)).not.toBeInTheDocument();
});
it('speichert das Recht "Anrufe & Anrufbeantworter" wie das Abschlussrecht', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfTelefonSehen: undefined }] });
    render(<BerechtigungenSection />);
    const checkbox = await screen.findByRole('checkbox', { name: /Anrufe & Anrufbeantworter/ });
    expect(checkbox).not.toBeChecked();
    expect(screen.getByText(/hört Nachrichten auf dem Anrufbeantworter ab und bekommt bei Anrufen das Anruf-Fenster/)).toBeInTheDocument();
    fireEvent.click(checkbox);
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body)).toMatchObject({ darfTelefonSehen: true, darfMonatAbschliessen: false });
});
it('zeigt Dokumenttypen in Klartext und koppelt Scannen an Sehen', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, berechtigungen: [{ typ: 'GUTSCHRIFT', darfSehen: false, darfScannen: false }] }] });
    render(<BerechtigungenSection />);
    const scannen = await screen.findByRole('checkbox', { name: 'Gutschrift scannen' });
    expect(screen.queryByText('GUTSCHRIFT')).not.toBeInTheDocument();
    fireEvent.click(scannen);
    expect(screen.getByRole('checkbox', { name: 'Gutschrift sehen' })).toBeChecked();
});
it('lädt das Häkchen für Webseiten-Anfragen und speichert es mit', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfWebseitenAnfragenPushen: true }] });
    render(<BerechtigungenSection />);
    const push = await screen.findByRole('checkbox', { name: /Neue Anfrage über Webseite/ });
    expect(push).toBeChecked();
    fireEvent.click(push);
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body)).toMatchObject({ darfWebseitenAnfragenPushen: false });
});
it('zeigt den Typ BELEG als Klartext', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, berechtigungen: [{ typ: 'BELEG', darfSehen: true, darfScannen: false }] }] });
    render(<BerechtigungenSection />);
    expect(await screen.findByRole('checkbox', { name: 'Belege (Kasse, Bank) sehen' })).toBeChecked();
    expect(screen.queryByText('BELEG')).not.toBeInTheDocument();
});
it('zeigt die Postfach-Karte ganz oben, auch während die Abteilungen noch laden', async () => {
    fetchMock.mockReturnValue(new Promise(() => {}));
    render(<BerechtigungenSection />);
    expect(screen.getByTestId('postfach-karte')).toBeInTheDocument();
    expect(screen.getByText(/Lade Einstellungen/)).toBeInTheDocument();
});
it('lädt den Haken "Zeiterfassung im Menü sehen" und speichert ihn über den bestehenden PUT', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfZeiterfassungSehen: true }] });
    render(<BerechtigungenSection />);
    const haken = await screen.findByRole('checkbox', { name: /Zeiterfassung im Menü sehen/ });
    expect(haken).toBeChecked();
    fireEvent.click(haken);
    expect(haken).not.toBeChecked();
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    const put = fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')!;
    expect(put[0]).toBe('/api/abteilungen/1/berechtigungen');
    expect(JSON.parse(put[1].body)).toMatchObject({ darfZeiterfassungSehen: false, darfMonatAbschliessen: false });
});
it('setzt den Haken "Zeiterfassung im Menü sehen" und schickt ihn mit', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfZeiterfassungSehen: false }] });
    render(<BerechtigungenSection />);
    const haken = await screen.findByRole('checkbox', { name: /Zeiterfassung im Menü sehen/ });
    expect(haken).not.toBeChecked();
    fireEvent.click(haken);
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body)).toMatchObject({ darfZeiterfassungSehen: true });
});
it('erklärt "Zeiterfassung im Menü sehen" im Info-Popover, ohne den Haken zu verändern', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfZeiterfassungSehen: true }] });
    render(<BerechtigungenSection />);
    const haken = await screen.findByRole('checkbox', { name: /Zeiterfassung im Menü sehen/ });
    fireEvent.click(screen.getByRole('button', { name: 'Mehr zu: Zeiterfassung im Menü sehen' }));
    const info = await screen.findByRole('dialog', { name: 'Zeiterfassung im Menü sehen' });
    expect(within(info).getByText('Was passiert im Hintergrund?')).toBeInTheDocument();
    expect(within(info).getByText('Was bewirkt das?')).toBeInTheDocument();
    expect(within(info).getByText(/Administratoren und die Geschäftsführung sehen ihn immer\. Gehört ein Mitarbeiter zu mehreren Abteilungen, reicht ein Haken/)).toBeInTheDocument();
    expect(within(info).getByText(/Lange Krankheit und den übrigen Seiten/)).toBeInTheDocument();
    expect(within(info).getByText(/Urlaubsanträge anderer Mitarbeiter an diesen Zugang auch nicht mehr heraus/)).toBeInTheDocument();
    expect(within(info).getByText(/kranke Kollegen nur als „Abwesend“/)).toBeInTheDocument();
    expect(within(info).getByText(/Das Stempeln und Urlaub-Beantragen in der Handy-App bleibt davon unberührt\. Ein PC-Zugang ohne verknüpften Mitarbeiter sieht den Bereich nur als Administrator/)).toBeInTheDocument();
    expect(haken).toBeChecked();
});
it('lädt das Recht "Aufschläge ändern", erklärt es im Info-Popover und speichert es mit', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfAufschlaegeAendern: undefined }] });
    render(<BerechtigungenSection />);
    const checkbox = await screen.findByRole('checkbox', { name: /Aufschläge ändern/ });
    expect(checkbox).not.toBeChecked();
    expect(screen.getByText(/den Aufschlag für alle Artikel und für ganze Artikelkategorien einstellen/)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Mehr zu: Aufschläge ändern/ }));
    expect(await screen.findByText(/Der Aufschlag direkt am Artikel kann weiterhin jeder Benutzer/)).toBeVisible();
    expect(checkbox).not.toBeChecked();

    fireEvent.click(checkbox);
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body)).toMatchObject({ darfAufschlaegeAendern: true, darfMonatAbschliessen: false });
});
it('ein schon gesetztes Recht "Aufschläge ändern" bleibt beim Speichern erhalten', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfAufschlaegeAendern: true }] });
    render(<BerechtigungenSection />);
    expect(await screen.findByRole('checkbox', { name: /Aufschläge ändern/ })).toBeChecked();
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body)).toMatchObject({ darfAufschlaegeAendern: true });
});
it('lädt das Recht "Kostenstellen verwalten", erklärt es im Info-Popover und speichert es mit', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfAufschlaegeAendern: true, darfKostenstellenVerwalten: undefined }] });
    render(<BerechtigungenSection />);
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
    render(<BerechtigungenSection />);
    expect(await screen.findByRole('checkbox', { name: /Kostenstellen verwalten/ })).toBeChecked();
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body))
        .toMatchObject({ darfKostenstellenVerwalten: true, darfAufschlaegeAendern: false });
});
it('zeigt die Karte „Abteilungen“ ganz oben, vor der Postfach-Karte', async () => {
    fetchMock.mockReturnValue(new Promise(() => {}));
    render(<BerechtigungenSection />);
    const abteilungen = screen.getByTestId('abteilungen-karte');
    expect(abteilungen.compareDocumentPosition(screen.getByTestId('postfach-karte')) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
});
it('verweist bei leerer Liste auf die Karte „Abteilungen“ statt auf die Arbeitsgänge', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [] });
    render(<BerechtigungenSection />);
    expect(await screen.findByText(/Noch keine Abteilungen\. Füg oben in der Karte „Abteilungen“ die erste hinzu/)).toBeInTheDocument();
    expect(screen.queryByText(/Arbeitsgänge/)).not.toBeInTheDocument();
});
it('lädt nach einer Änderung an den Abteilungen leise nach: neue Karte erscheint, ungespeicherte Häkchen bleiben', async () => {
    fetchMock.mockResolvedValueOnce({ ok: true, json: async () => [abteilung] });
    render(<BerechtigungenSection />);
    const haken = await screen.findByRole('checkbox', { name: /Monate abschließen und wieder öffnen/ });
    fireEvent.click(haken);
    expect(haken).toBeChecked();

    fetchMock.mockResolvedValueOnce({ ok: true, json: async () => [
        { ...abteilung, abteilungName: 'Werkstatt' },
        { ...abteilung, abteilungId: 2, abteilungName: 'Montage' },
    ] });
    expect(screen.getByTestId('postfach-karte')).toHaveAttribute('data-stand', '0');
    act(() => abteilungGeaendert.aufruf());

    expect(await screen.findByRole('heading', { name: 'Montage' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Werkstatt' })).toBeInTheDocument();
    expect(screen.queryByText(/Lade Einstellungen/)).not.toBeInTheDocument();
    const [werkstattHaken] = screen.getAllByRole('checkbox', { name: /Monate abschließen und wieder öffnen/ });
    expect(werkstattHaken).toBeChecked();
    expect(fetchMock).toHaveBeenLastCalledWith('/api/abteilungen/berechtigungen');
    // Auch die Postfach-Karte lädt nach einer Änderung an den Abteilungen neu.
    expect(screen.getByTestId('postfach-karte')).toHaveAttribute('data-stand', '1');
});
it('lädt den Haken „Darf „Finanzen & Controlling“ sehen“, speichert ihn mit und erklärt ihn', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [{ ...abteilung, darfFinanzenSehen: undefined }] });
    render(<BerechtigungenSection />);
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
    render(<BerechtigungenSection />);
    const haken = await screen.findByRole('checkbox', { name: /Darf Löhne & Lohnabrechnungen sehen/ });
    expect(haken).toBeChecked();

    fireEvent.click(screen.getByRole('button', { name: 'Mehr zu: Darf Löhne & Lohnabrechnungen sehen' }));
    const info = await screen.findByRole('dialog', { name: 'Darf Löhne & Lohnabrechnungen sehen' });
    expect(within(info).getByText(/sehen und bearbeiten Löhne: Lohnabrechnungen, Stundenlöhne und Monatslöhne in den Mitarbeiter-Stammdaten und die Lohnkosten in der Erfolgsanalyse, auch ohne Admin zu sein\./)).toBeInTheDocument();
    expect(within(info).getByText(/Sie können Löhne auch ändern\. Admins und der Geschäftsführer sehen Löhne immer\. In der Handy-App sind Löhne nie sichtbar\. Ob jemand Geschäftsführer ist und zu welchen Abteilungen er gehört, ändern weiter nur Admins\./)).toBeInTheDocument();

    fireEvent.click(haken);
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(JSON.parse(fetchMock.mock.calls.find(c => c[1]?.method === 'PUT')![1].body)).toMatchObject({ darfLohnSehen: false });
});

it('erklärt bei den Eingangsrechnungen, wer genehmigen und wer nur überweisen darf', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => [abteilung] });
    render(<BerechtigungenSection />);
    expect(await screen.findByText('Sieht alle Eingangsrechnungen, kann sie genehmigen und überweisen.')).toBeInTheDocument();
    expect(screen.getByText('Sieht nur schon genehmigte Eingangsrechnungen und kann sie überweisen und als bezahlt markieren (Buchhaltung).')).toBeInTheDocument();
});
