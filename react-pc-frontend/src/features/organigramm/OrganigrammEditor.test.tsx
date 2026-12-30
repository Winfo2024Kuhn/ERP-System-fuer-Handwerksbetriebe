import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { ToastProvider } from '../../components/ui/toast';
import { MAX_LINIEN } from './karten';
import { OrganigrammEditor } from './OrganigrammEditor';
import { testInhalt, testKarte, testVerbindung } from './testDaten';
import type { BausteinMitarbeiter, Organigramm, OrganigrammBausteine } from './typen';

const KEINE = { neueMitarbeiter: [], ausgeschieden: 0, neueAbteilungen: [], entfallen: 0 };
const mensch = (id: number, name: string): BausteinMitarbeiter => ({ id, name, positionId: null, positionName: null, abteilungen: [], geschaeftsfuehrung: false });
const MAX = mensch(1, 'Max Mustermann');
const ERIKA = mensch(2, 'Erika Musterfrau');
const BAUSTEINE: OrganigrammBausteine = { mitarbeiter: [MAX], abteilungen: [{ id: 5, name: 'Werkstatt' }], positionen: [] };
const MIT_ERIKA = { ...BAUSTEINE, mitarbeiter: [ERIKA, MAX] };
const ERIKA_NEU = { ...KEINE, neueMitarbeiter: [{ id: 2, name: 'Erika Musterfrau' }] };
const START: Organigramm = {
  vorhanden: true, version: 3, geaendertAm: null, geaendertVon: null, aenderungen: KEINE,
  firma: { name: 'Mustermann Metallbau', farbe: '#500010', logoVorhanden: false },
  inhalt: testInhalt({ karten: [testKarte('a', 20, 40, { titel: 'Büro' }), testKarte('m', 90, 40, { art: 'MITARBEITER', titel: null, mitarbeiterId: 1, stammName: 'Max Mustermann' })] }),
};

interface Anfrage { aufruf: string; body: { version: number; notiz?: string; bekannt?: { mitarbeiterIds: number[]; abteilungIds: number[] }; inhalt: { titel: string; karten: { titel: string | null }[] } } }
let anfragen: Anfrage[];
/** Was der Server gerade weiß; Tests ändern es mittendrin. */
let server: { organigramm: Organigramm; bausteine: OrganigrammBausteine; antworten: Record<string, (() => Promise<Response>)[]> };

const antwort = (daten: unknown, status = 200) => Promise.resolve(new Response(JSON.stringify(daten), { status }));
const VERALTET = () => antwort({ message: 'Das Organigramm wurde inzwischen geändert.', code: 'VERALTET' }, 409);
const aufrufe = () => anfragen.map((a) => a.aufruf);
const puts = () => anfragen.filter((a) => a.aufruf === 'PUT /api/organigramm');

beforeEach(() => {
  anfragen = [];
  server = { organigramm: START, bausteine: BAUSTEINE, antworten: {} };
  localStorage.clear();
  vi.stubGlobal('innerWidth', 1440);
  vi.stubGlobal('fetch', vi.fn((url: string, init?: RequestInit) => {
    const aufruf = `${init?.method ?? 'GET'} ${url}`;
    const body = typeof init?.body === 'string' ? JSON.parse(init.body) : null;
    if (url.startsWith('/api/organigramm')) anfragen.push({ aufruf, body });
    const eigene = server.antworten[aufruf]?.shift();
    if (eigene) return eigene();
    if (aufruf === 'GET /api/organigramm/bausteine') return antwort(server.bausteine);
    if (aufruf === 'GET /api/organigramm') return antwort(server.organigramm);
    if (aufruf === 'PUT /api/organigramm') {
      server.organigramm = { ...START, version: body.version + 1, inhalt: { ...START.inhalt!, titel: body.inhalt.titel } };
      return antwort(server.organigramm);
    }
    if (aufruf === 'POST /api/organigramm/staende') return antwort({ id: 1, nummer: 1 }, 201);
    return antwort({ eintraege: [], gesamt: 0 });
  }));
});
afterEach(() => vi.unstubAllGlobals());

function zeige(organigramm: Organigramm = START) {
  server.organigramm = organigramm;
  const router = createMemoryRouter([{ path: '*', element: <OrganigrammEditor organigramm={organigramm} bausteine={BAUSTEINE} zurueck="/" /> }]);
  render(<ToastProvider><ConfirmProvider><RouterProvider router={router} /></ConfirmProvider></ToastProvider>);
  return userEvent.setup();
}
const speichern = () => screen.getByRole('button', { name: 'Speichern' });
const titelFeld = () => within(screen.getByRole('complementary', { name: 'Eigenschaften' })).getByLabelText('Titel');
const status = () => screen.getAllByRole('status').map((s) => s.textContent);

async function aendereTitel(user: ReturnType<typeof userEvent.setup>, text: string) {
  await user.clear(titelFeld());
  await user.type(titelFeld(), `${text}{Enter}`);
}
/** Anderes Fenster und zurück: Der Browser meldet beides, Fokus und Sichtbarkeit. */
function kommeZurueck() {
  act(() => {
    fireEvent(window, new Event('blur'));
    fireEvent(window, new Event('focus'));
    fireEvent(document, new Event('visibilitychange'));
  });
}

describe('Speichern bestätigt nur Gesehenes', () => {
  it('schickt mit, welche Mitarbeiter und Abteilungen zu sehen waren', async () => {
    const user = zeige();
    server.bausteine = MIT_ERIKA;
    await aendereTitel(user, 'Unser Betrieb');
    await user.click(speichern());
    await waitFor(() => expect(puts()).toHaveLength(1));
    // Erika kam dazu, stand aber noch nicht im Editor.
    expect(puts()[0].body.bekannt).toEqual({ mitarbeiterIds: [1], abteilungIds: [5] });
  });

  it('zeigt nach dem Speichern, was noch ungesehen ist, lädt nach und bestätigt es beim nächsten Speichern', async () => {
    const user = zeige();
    server.bausteine = MIT_ERIKA;
    server.antworten['PUT /api/organigramm'] = [() => {
      server.organigramm = { ...START, version: 4, aenderungen: ERIKA_NEU };
      return antwort(server.organigramm);
    }];
    await aendereTitel(user, 'Unser Betrieb');
    await user.click(speichern());
    expect(await screen.findByText(/1 neuer Mitarbeiter/)).toBeVisible();
    expect(await screen.findByTitle('Erika Musterfrau einsetzen')).toHaveTextContent('Neu');
    expect(screen.queryByText('Alles gespeichert')).not.toBeInTheDocument();
    await user.click(speichern());
    await waitFor(() => expect(puts()).toHaveLength(2));
    expect(puts()[1].body).toMatchObject({ version: 4, bekannt: { mitarbeiterIds: [2, 1] } });
    expect(await screen.findByText('Alles gespeichert')).toBeVisible();
  });

  it('sagt im Status, dass Speichern die Änderungen im Betrieb bestätigt', async () => {
    zeige({ ...START, aenderungen: ERIKA_NEU });
    expect(status()).toContain('Noch zu bestätigen');
    expect(screen.queryByText('Alles gespeichert')).not.toBeInTheDocument();
    expect(screen.getByText(/Speichern bestätigt das\./)).toBeVisible();
    expect(speichern()).toHaveAttribute('title', 'Bestätigt die Änderungen im Betrieb (Strg+S)');
  });
});

describe('Zurück im Tab', () => {
  it('lädt einmal nach, zeigt Neues und lässt die eigene Arbeit samt offenem Feld in Ruhe', async () => {
    const user = zeige();
    await aendereTitel(user, 'Unser Betrieb');
    await user.clear(titelFeld());
    await user.type(titelFeld(), 'Halb getip');
    // Inzwischen kam Erika dazu, Max ging, und jemand anderes hat gespeichert.
    server.bausteine = { ...BAUSTEINE, mitarbeiter: [ERIKA] };
    server.organigramm = { ...START, version: 9, inhalt: testInhalt({ titel: 'Fremder Titel' }), aenderungen: { ...ERIKA_NEU, ausgeschieden: 1 } };
    kommeZurueck();
    expect(await screen.findByTitle('Erika Musterfrau einsetzen')).toHaveTextContent('Neu');
    expect(anfragen.map((a) => a.aufruf)).toEqual(['GET /api/organigramm/bausteine', 'GET /api/organigramm']);
    expect(titelFeld()).toHaveValue('Halb getip');
    expect(titelFeld()).toHaveFocus();
    expect(screen.getByRole('button', { name: 'Rückgängig: Titel geändert' })).toBeEnabled();
    // Auch die Karte des Ausgeschiedenen zeigt es, erst dann darf Speichern es bestätigen.
    expect(screen.getByTestId('zeichenflaeche')).toHaveTextContent('Position offen');
    expect(screen.getByTestId('zeichenflaeche')).not.toHaveTextContent('Fremder Titel');
    server.antworten['PUT /api/organigramm'] = [VERALTET];
    await user.click(speichern());
    expect(await screen.findByRole('dialog', { name: 'Inzwischen geändert' })).toBeVisible();
    // Die alte Version bleibt, damit der Server den Konflikt bemerkt.
    expect(puts()[0].body).toMatchObject({ version: 3, inhalt: { titel: 'Halb getip' }, bekannt: { mitarbeiterIds: [2], abteilungIds: [5] } });
  });

  it('lädt erst die Bausteine, dann das Organigramm, damit niemand ungemeldet dazwischen rutscht', async () => {
    zeige();
    let liefere = () => {};
    server.antworten['GET /api/organigramm/bausteine'] = [() => new Promise((fertig) => { liefere = () => fertig(new Response(JSON.stringify(BAUSTEINE))); })];
    kommeZurueck();
    await waitFor(() => expect(aufrufe()).toEqual(['GET /api/organigramm/bausteine']));
    await act(async () => { liefere(); });
    await waitFor(() => expect(aufrufe()).toEqual(['GET /api/organigramm/bausteine', 'GET /api/organigramm']));
  });

  it('zählt nachgeladene Namen auch nach einer zurückgenommenen Bearbeitung nicht als Änderung', async () => {
    const user = zeige();
    server.bausteine = { ...BAUSTEINE, mitarbeiter: [{ ...MAX, name: 'Max Beispiel' }] };
    kommeZurueck();
    await waitFor(() => expect(screen.getByTestId('zeichenflaeche')).toHaveTextContent('Max Beispiel'));
    await user.click(screen.getByTitle('Werkstatt einsetzen'));
    expect(screen.getByText('Nicht gespeichert')).toBeVisible();
    await user.click(screen.getByRole('button', { name: 'Karte löschen' }));
    expect(screen.getByText('Alles gespeichert')).toBeVisible();
  });

  it('macht aus dem Nachladen keine ungespeicherte Änderung', async () => {
    zeige();
    server.bausteine = { ...BAUSTEINE, mitarbeiter: [{ ...MAX, name: 'Max Beispiel' }] };
    kommeZurueck();
    await waitFor(() => expect(screen.getByTestId('zeichenflaeche')).toHaveTextContent('Max Beispiel'));
    expect(screen.getByText('Alles gespeichert')).toBeVisible();
    expect(screen.getByRole('button', { name: 'Rückgängig' })).toBeDisabled();
  });

  it('behält den alten Stand, wenn das Nachladen scheitert', async () => {
    const user = zeige();
    server.bausteine = MIT_ERIKA;
    server.organigramm = { ...START, aenderungen: ERIKA_NEU };
    server.antworten['GET /api/organigramm/bausteine'] = [() => antwort({ message: 'Gerade nicht möglich.' }, 503)];
    kommeZurueck();
    expect(await screen.findByText('Gerade nicht möglich.')).toBeVisible();
    expect(screen.queryByText(/1 neuer Mitarbeiter/)).not.toBeInTheDocument();
    expect(screen.getByTitle('Max Mustermann einsetzen')).toBeVisible();
    await aendereTitel(user, 'Unser Betrieb');
    await user.click(speichern());
    await waitFor(() => expect(puts()).toHaveLength(1));
    expect(puts()[0].body.bekannt).toEqual({ mitarbeiterIds: [1], abteilungIds: [5] });
  });

  it('verwirft eine Nachlade-Antwort, die erst nach dem Speichern kommt', async () => {
    const user = zeige();
    let liefere = () => {};
    server.antworten['GET /api/organigramm'] = [() => new Promise((fertig) => {
      liefere = () => fertig(new Response(JSON.stringify({ ...START, aenderungen: ERIKA_NEU })));
    })];
    await aendereTitel(user, 'Unser Betrieb');
    kommeZurueck();
    await waitFor(() => expect(aufrufe()).toContain('GET /api/organigramm'));
    await user.click(speichern());
    expect(await screen.findByText('Alles gespeichert')).toBeVisible();
    await act(async () => { liefere(); });
    expect(screen.getByText('Alles gespeichert')).toBeVisible();
    expect(screen.queryByText(/1 neuer Mitarbeiter/)).not.toBeInTheDocument();
  });
});

describe('409 beim Speichern', () => {
  async function bisZumDialog(antworten: (() => Promise<Response>)[] = [VERALTET]) {
    const user = zeige();
    server.antworten['PUT /api/organigramm'] = antworten;
    await aendereTitel(user, 'Unser Betrieb');
    server.organigramm = { ...START, version: 7, inhalt: testInhalt({ titel: 'Fremder Titel' }) };
    await user.click(speichern());
    const dialog = within(await screen.findByRole('dialog', { name: 'Inzwischen geändert' }));
    return { user, dialog };
  }

  it('meldet BELEGT nur kurz; noch einmal speichern reicht', async () => {
    const user = zeige();
    server.antworten['PUT /api/organigramm'] = [() => antwort({ message: 'Gerade belegt. Speichere gleich noch einmal.', code: 'BELEGT' }, 409)];
    await aendereTitel(user, 'Unser Betrieb');
    await user.click(speichern());
    expect(await screen.findByText('Gerade belegt. Speichere gleich noch einmal.')).toBeVisible();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    await user.click(speichern());
    expect(await screen.findByText('Alles gespeichert')).toBeVisible();
    expect(puts().map((p) => p.body.version)).toEqual([3, 3]);
  });

  it('fragt auch ohne Code und lässt weiterbearbeiten', async () => {
    const { user, dialog } = await bisZumDialog([() => antwort({ message: 'Das Organigramm wurde inzwischen geändert.' }, 409)]);
    expect(dialog.getByText(/Das Organigramm wurde inzwischen geändert\./)).toBeVisible();
    expect(dialog.getByText(/bleibt unter „Stände“ erhalten/)).toBeVisible();
    expect(dialog.getByText(/verwirft deine ungespeicherten Änderungen/)).toBeVisible();
    await user.click(dialog.getByRole('button', { name: 'Weiter bearbeiten' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(titelFeld()).toHaveValue('Unser Betrieb');
    expect(screen.getByText('Nicht gespeichert')).toBeVisible();
  });

  it('hält beim Speichern des eigenen Stands erst den fremden fest', async () => {
    const { user, dialog } = await bisZumDialog();
    anfragen = [];
    await user.click(dialog.getByRole('button', { name: 'Meinen Stand speichern' }));
    expect(await screen.findByText('Alles gespeichert')).toBeVisible();
    expect(aufrufe()).toEqual(['GET /api/organigramm', 'POST /api/organigramm/staende', 'PUT /api/organigramm']);
    expect(anfragen[1].body.notiz).toBe('Vor dem Überschreiben');
    expect(anfragen[2].body).toMatchObject({ version: 7, inhalt: { titel: 'Unser Betrieb' }, bekannt: { mitarbeiterIds: [1], abteilungIds: [5] } });
    expect(titelFeld()).toHaveValue('Unser Betrieb');
  });

  it('speichert nicht, wenn sich der fremde Stand nicht festhalten lässt', async () => {
    const { user, dialog } = await bisZumDialog([VERALTET, VERALTET]);
    server.antworten['POST /api/organigramm/staende'] = [() => antwort({ message: 'Gerade belegt.', code: 'BELEGT' }, 409)];
    await user.click(dialog.getByRole('button', { name: 'Meinen Stand speichern' }));
    expect(await screen.findByText(/^Nicht gespeichert, weil sich der andere Stand nicht festhalten ließ\. Gerade belegt\./)).toBeVisible();
    expect(puts()).toHaveLength(1);
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(titelFeld()).toHaveValue('Unser Betrieb');
    // Der Weg über den Dialog bleibt offen: noch einmal speichern fragt wieder.
    await user.click(speichern());
    expect(await screen.findByRole('dialog', { name: 'Inzwischen geändert' })).toBeVisible();
  });

  it('fragt erneut, wenn schon wieder jemand schneller war', async () => {
    const { user, dialog } = await bisZumDialog([VERALTET, VERALTET]);
    await user.click(dialog.getByRole('button', { name: 'Meinen Stand speichern' }));
    await waitFor(() => expect(puts()).toHaveLength(2));
    await user.click(within(await screen.findByRole('dialog', { name: 'Inzwischen geändert' })).getByRole('button', { name: 'Meinen Stand speichern' }));
    expect(await screen.findByText('Alles gespeichert')).toBeVisible();
    expect(puts()).toHaveLength(3);
  });

  it('hält denselben fremden Stand nur einmal fest, einen neueren wieder', async () => {
    const belegt = () => antwort({ message: 'Gerade belegt.', code: 'BELEGT' }, 409);
    const { user, dialog } = await bisZumDialog([VERALTET, belegt, VERALTET, belegt, VERALTET]);
    const staende = () => aufrufe().filter((a) => a === 'POST /api/organigramm/staende').length;
    await user.click(dialog.getByRole('button', { name: 'Meinen Stand speichern' }));
    await waitFor(() => expect(puts()).toHaveLength(2));
    expect(staende()).toBe(1);
    const nochmal = async () => {
      await waitFor(() => expect(speichern()).toBeEnabled());
      await user.click(speichern());
      await user.click(within(await screen.findByRole('dialog', { name: 'Inzwischen geändert' })).getByRole('button', { name: 'Meinen Stand speichern' }));
    };
    await nochmal();
    await waitFor(() => expect(puts()).toHaveLength(4));
    expect(staende()).toBe(1);
    server.organigramm = { ...server.organigramm, version: 8 };
    await nochmal();
    expect(await screen.findByText('Alles gespeichert')).toBeVisible();
    expect(staende()).toBe(2);
    expect(puts().at(-1)!.body.version).toBe(8);
  });

  it('versucht das Festhalten erneut, solange der fremde Stand nicht gesichert ist', async () => {
    const { user, dialog } = await bisZumDialog([VERALTET, VERALTET]);
    server.antworten['POST /api/organigramm/staende'] = [() => antwort({ message: 'Gerade belegt.', code: 'BELEGT' }, 409)];
    await user.click(dialog.getByRole('button', { name: 'Meinen Stand speichern' }));
    await screen.findByText(/nicht festhalten ließ/);
    await user.click(speichern());
    await user.click(within(await screen.findByRole('dialog', { name: 'Inzwischen geändert' })).getByRole('button', { name: 'Meinen Stand speichern' }));
    expect(await screen.findByText('Alles gespeichert')).toBeVisible();
    expect(aufrufe().filter((a) => a === 'POST /api/organigramm/staende')).toHaveLength(2);
  });

  it('sperrt das Bearbeiten beim Neuladen und behält bei einem Fehler die eigene Arbeit', async () => {
    const { user, dialog } = await bisZumDialog();
    let scheitere = () => {};
    server.antworten['GET /api/organigramm'] = [() => new Promise((fertig) => { scheitere = () => fertig(new Response(JSON.stringify({ message: 'Gerade nicht möglich.' }), { status: 503 })); })];
    await user.click(dialog.getByRole('button', { name: 'Neu laden' }));
    await waitFor(() => expect(aufrufe().at(-1)).toBe('GET /api/organigramm'));
    expect(dialog.getByRole('button', { name: 'Neu laden' })).toHaveAttribute('aria-busy', 'true');
    for (const name of ['Neu laden', 'Weiter bearbeiten', 'Meinen Stand speichern']) expect(dialog.getByRole('button', { name })).toBeDisabled();
    await user.keyboard('{Escape}');
    expect(screen.getByRole('dialog', { name: 'Inzwischen geändert' })).toBeVisible();
    await act(async () => { scheitere(); });
    expect(await screen.findByText('Gerade nicht möglich.')).toBeVisible();
    await user.click(dialog.getByRole('button', { name: 'Weiter bearbeiten' }));
    expect(titelFeld()).toHaveValue('Unser Betrieb');
    expect(screen.getByText('Nicht gespeichert')).toBeVisible();
  });

  it('holt mit „Neu laden“ Blatt und Bausteine vom Server', async () => {
    const { user, dialog } = await bisZumDialog();
    server.bausteine = MIT_ERIKA;
    await user.click(dialog.getByRole('button', { name: 'Neu laden' }));
    expect(await screen.findByTitle('Erika Musterfrau einsetzen')).toBeVisible();
    expect(titelFeld()).toHaveValue('Fremder Titel');
    expect(screen.getByText('Alles gespeichert')).toBeVisible();
  });
});

describe('Wiederherstellen', () => {
  const PFAD = 'POST /api/organigramm/staende/4/wiederherstellen';
  async function stelleHer(erste: () => Promise<Response>) {
    const user = zeige();
    server.antworten['GET /api/organigramm/staende?seite=0&groesse=25'] = [() => antwort({ gesamt: 1, eintraege: [{ id: 4, nummer: 4, erstelltAm: '2026-12-01T10:00:00', erstelltVon: null, notiz: null, anzahlKarten: 1, format: 'A3', ausrichtung: 'QUER' }] })];
    server.antworten[PFAD] = [erste];
    await user.click(screen.getByRole('button', { name: 'Stände' }));
    await user.click(await screen.findByRole('button', { name: 'Wiederherstellen' }));
    await user.click(within(await screen.findByRole('dialog', { name: 'Stand 4 wiederherstellen' })).getByRole('button', { name: 'Wiederherstellen' }));
    return user;
  }

  it('schickt das Gesehene mit und lädt nach, was noch ansteht', async () => {
    server.bausteine = MIT_ERIKA;
    await stelleHer(() => {
      server.organigramm = { ...START, version: 4, inhalt: testInhalt({ titel: 'Alter Stand' }), aenderungen: ERIKA_NEU };
      return antwort(server.organigramm);
    });
    expect(await screen.findByTitle('Erika Musterfrau einsetzen')).toHaveTextContent('Neu');
    expect(anfragen.find((a) => a.aufruf === PFAD)!.body).toEqual({ version: 3, bekannt: { mitarbeiterIds: [1], abteilungIds: [5] } });
    expect(titelFeld()).toHaveValue('Alter Stand');
  });

  it('bietet bei VERALTET nur Neu laden an, denn der eigene Stand war nicht gemeint', async () => {
    await stelleHer(VERALTET);
    const dialog = within(await screen.findByRole('dialog', { name: 'Inzwischen geändert' }));
    expect(dialog.queryByRole('button', { name: 'Meinen Stand speichern' })).not.toBeInTheDocument();
    expect(dialog.getByRole('button', { name: 'Neu laden' })).toBeVisible();
  });
});

describe('Obergrenze für Linien', () => {
  it('sagt Bescheid, statt den Server ablehnen zu lassen', async () => {
    const karten = Array.from({ length: 50 }, (_, i) => testKarte(`k${i}`, 20, 40, i ? {} : { titel: 'Erste' }));
    const paare = karten.flatMap((a, i) => karten.slice(i + 1).map((b) => testVerbindung(a.id, b.id, { punkte: [{ x: 1, y: 1 }, { x: 1, y: 2 }] }))).slice(0, MAX_LINIEN);
    const user = zeige({ ...START, inhalt: testInhalt({ karten, verbindungen: paare }) });
    const knoten = screen.getByTestId('zeichenflaeche').querySelector<HTMLElement>('.react-flow__node[data-id="k0"]')!;
    knoten.focus();
    await user.keyboard('{Enter}');
    await user.click(await screen.findByRole('button', { name: /darunter/i }));
    expect(await screen.findByText('Auf ein Blatt passen höchstens 1000 Linien.')).toBeVisible();
    expect(screen.getByText('Alles gespeichert')).toBeVisible();
  });
});
