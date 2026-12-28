import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../ui/toast';
import { BereichProbe } from '../testHilfen';
import { DateiOrdnerSection } from './DateiOrdnerSection';

const FREIGABE = '\\\\erp-dateien.example.ts.net\\CADdrawings';
const FREIGABE_PFAD = '/app/uploads/CADdrawings';
const ALTE_ADRESSE = '\\\\BUERO-PC\\Zeichnungen';
const FELD = 'Netzwerk-Adresse für Kollegen (optional)';
const HINWEIS = 'Ordner-Freigabe des ERP ist eingeschaltet';
const ANLEITUNG = 'So gibst du den Ordner im Netzwerk frei';
const FREIGEBEN = 'Oder: Ordner automatisch freigeben';
const DIENST_HINWEIS = 'Ordner-Freigabe für Kollegen (optional)';
const ORDNER_WINDOWS = 'Ordner auf diesem Rechner';
const ORDNER_SERVER = 'Ordner auf dem Server';
const ADRESSE_LEER_WINDOWS = 'So erreichen andere Rechner den Ordner. Leer lassen, wenn nur dieser Rechner ihn nutzt.';
const ADRESSE_LEER_SERVER = 'So erreichen andere Rechner den Ordner. Leer lassen, wenn ihr Dateien nur hoch- und herunterladet.';
const SCHON_FREIGEGEBEN = 'Ist der Ordner bei euch schon anders freigegeben, trag oben diese Adresse ein.';
const ADRESSE_DA = 'Oben steht schon eine Adresse. Passt sie, brauchst du hier nichts zu tun. Sonst bringt das ERP den Dienst „Ordner-Freigabe“ mit. Einschalten kann ihn, wer euren Server betreut.';
const EINTRAGEN = 'Diese Adresse eintragen';
const ORDNER_WARNUNG = 'So würden die Links ins Leere zeigen.';
const ERST_SPEICHERN = 'Die neue Netzwerk-Adresse ist noch nicht gespeichert. Das Hilfsprogramm bekommt die gespeicherte Adresse.';
const LAUNCHER_SATZ = 'Benutzer und Passwort für den Ordner stecken schon in der Einrichtung';
const LAUNCHER_ERST_SPEICHERN = 'Trag erst unter „Ablageort“ die Adresse der Ordner-Freigabe ein und speichere sie';

const oeffne = (thema: string) => fireEvent.click(screen.getByRole('link', { name: new RegExp(`^${thema}`) }));

describe('DateiOrdnerSection – Ordner-Freigabe aus dem ERP-Paket', () => {
    let antwort: Record<string, unknown>;
    let gesendet: { pfad: string; networkUrl: string } | null;

    beforeEach(() => {
        antwort = {
            pfad: FREIGABE_PFAD,
            networkUrl: ALTE_ADRESSE,
            konfiguriert: true,
            containerFreigabe: FREIGABE,
            containerFreigabePfad: FREIGABE_PFAD,
            windowsServer: false,
        };
        gesendet = null;
        vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
            if (url === '/api/settings/datei-ordner' && init?.method === 'PUT') {
                gesendet = JSON.parse(String(init.body));
                return new Response('{}', { status: 200 });
            }
            if (url === '/api/settings/datei-ordner') {
                return new Response(JSON.stringify(antwort), { status: 200 });
            }
            return new Response('{}', { status: 404 });
        }));
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    function zeige() {
        return render(<ToastProvider><BereichProbe Bereich={DateiOrdnerSection} /></ToastProvider>);
    }

    it('verhält sich ohne Freigabe wie bisher: kein Hinweis, Windows-Anleitung da', async () => {
        antwort = { pfad: 'C:\\Zeichnungen', networkUrl: ALTE_ADRESSE, konfiguriert: true, containerFreigabe: null, containerFreigabePfad: null, windowsServer: true };
        zeige();

        await screen.findByLabelText(FELD);
        expect(screen.queryByText(HINWEIS)).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: EINTRAGEN })).not.toBeInTheDocument();
        expect(screen.queryByText(DIENST_HINWEIS)).not.toBeInTheDocument();
        expect(screen.getByLabelText(ORDNER_WINDOWS)).toHaveAttribute('placeholder', 'C:\\Zeichnungen');
        expect(screen.getByText('Ein Ordner, ein Netzlaufwerk (Z:\\Zeichnungen) oder eine Netzwerk-Adresse.')).toBeInTheDocument();
        expect(screen.getByText(ADRESSE_LEER_WINDOWS)).toBeInTheDocument();
        expect(screen.queryByLabelText(ORDNER_SERVER)).not.toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: ANLEITUNG }));
        expect(screen.getByRole('button', { name: FREIGEBEN })).toBeEnabled();
        oeffne('Dateien am PC öffnen');
        expect(await screen.findByRole('heading', { name: 'Dateien direkt am PC öffnen' })).toBeInTheDocument();
        expect(screen.queryByText(LAUNCHER_SATZ, { exact: false })).not.toBeInTheDocument();
        expect(screen.queryByText(LAUNCHER_ERST_SPEICHERN, { exact: false })).not.toBeInTheDocument();
    });

    it('behandelt ein fehlendes Feld (älterer Server) wie keine Freigabe', async () => {
        antwort = { pfad: 'C:\\Zeichnungen', networkUrl: ALTE_ADRESSE, konfiguriert: true };
        zeige();

        await screen.findByLabelText(FELD);
        expect(screen.queryByText(HINWEIS)).not.toBeInTheDocument();
        expect(screen.queryByText(DIENST_HINWEIS)).not.toBeInTheDocument();
        expect(screen.getByRole('button', { name: ANLEITUNG })).toBeInTheDocument();
    });

    it('nennt ohne Windows und ohne Freigabe nur den Dienst: keine Anleitung, kein Knopf, keine Windows-Pfade', async () => {
        antwort = { pfad: FREIGABE_PFAD, networkUrl: '', konfiguriert: true, containerFreigabe: null, containerFreigabePfad: null, windowsServer: false };
        const { container } = zeige();

        const hinweis = await screen.findByRole('region', { name: DIENST_HINWEIS });
        expect(hinweis).toHaveTextContent('Du brauchst sie nur, wenn ihr Zeichnungen und Tabellen direkt am PC öffnen wollt.');
        expect(hinweis).toHaveTextContent('Einschalten kann den Dienst, wer euren Server betreut. Sobald er läuft, steht hier die Adresse zum Eintragen.');
        expect(within(hinweis).getByText(SCHON_FREIGEGEBEN)).toBeInTheDocument();
        expect(screen.getByText(ADRESSE_LEER_SERVER)).toBeInTheDocument();
        expect(screen.queryByText(ADRESSE_LEER_WINDOWS)).not.toBeInTheDocument();
        expect(screen.queryByLabelText(ORDNER_WINDOWS)).not.toBeInTheDocument();
        expect(within(hinweis).getAllByRole('button')).toEqual([within(hinweis).getByRole('button', { name: 'Mehr zu: Ordner-Freigabe für Kollegen' })]);
        expect(screen.queryByRole('button', { name: ANLEITUNG })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: FREIGEBEN })).not.toBeInTheDocument();
        expect(screen.queryByText(HINWEIS)).not.toBeInTheDocument();

        const pfadFeld = screen.getByLabelText(ORDNER_SERVER);
        expect(pfadFeld).toHaveAttribute('placeholder', '/app/uploads/CADdrawings');
        expect(screen.getByText('Ein Ordner auf dem Server, auf dem das Programm läuft. Meist passt der eingetragene schon.')).toBeInTheDocument();
        // Die PCs brauchen die Adresse weiter genau in diesem Format.
        expect(screen.getByLabelText(FELD)).toHaveAttribute('placeholder', '\\\\server\\zeichnungen');
        const sichtbar = [container.textContent, ...Array.from(container.querySelectorAll('input'), (feld) => feld.placeholder)].join(' ');
        expect(sichtbar).not.toMatch(/Windows|C:\\|Z:\\/);

        fireEvent.click(within(hinweis).getByRole('button', { name: 'Mehr zu: Ordner-Freigabe für Kollegen' }));
        const erklaerung = screen.getByRole('dialog', { name: 'Ordner-Freigabe für Kollegen' });
        expect(erklaerung).toHaveTextContent('Er meldet dem Programm seine Adresse von selbst.');
        expect(erklaerung).toHaveTextContent('Ohne sie funktioniert alles andere wie gewohnt, auch Hochladen und Herunterladen.');
    });

    it('drängt den Dienst nicht auf, wenn schon eine Netzwerk-Adresse im Feld steht', async () => {
        antwort = { pfad: FREIGABE_PFAD, networkUrl: ALTE_ADRESSE, konfiguriert: true, containerFreigabe: null, containerFreigabePfad: null, windowsServer: false };
        zeige();

        const hinweis = await screen.findByRole('region', { name: DIENST_HINWEIS });
        expect(within(hinweis).getByText(ADRESSE_DA)).toBeInTheDocument();
        expect(within(hinweis).queryByText(SCHON_FREIGEGEBEN)).not.toBeInTheDocument();
        expect(hinweis).not.toHaveTextContent('Du brauchst sie nur');

        // Nur Leerzeichen sind keine Adresse.
        fireEvent.change(screen.getByLabelText(FELD), { target: { value: ' ' } });
        expect(within(hinweis).queryByText(ADRESSE_DA)).not.toBeInTheDocument();
        expect(within(hinweis).getByText(SCHON_FREIGEGEBEN)).toBeInTheDocument();
    });

    it.each([
        { windowsServer: true, text: 'Einen lokalen Ordner (C:\\Zeichnungen), ein Netzlaufwerk (Z:\\Zeichnungen) oder eine Netzwerk-Adresse (\\\\server\\zeichnungen).' },
        { windowsServer: false, text: 'Einen Ordner auf dem Server, z. B. /app/uploads/CADdrawings. In Docker muss er unter /app/uploads liegen. Laufwerke wie Z: und Netzwerk-Adressen gehen hier nicht.' },
    ])('erklärt am Ablageort, was man eintragen kann (Windows: $windowsServer)', async ({ windowsServer, text }) => {
        antwort = { ...antwort, containerFreigabe: null, containerFreigabePfad: null, windowsServer };
        zeige();

        fireEvent.click(await screen.findByRole('button', { name: 'Mehr zu: Ablageort für Zeichnungen und Dateien' }));
        expect(screen.getByRole('dialog', { name: 'Ablageort für Zeichnungen und Dateien' })).toHaveTextContent(text);
    });

    it('zeigt die Adresse der Freigabe und blendet die Windows-Anleitung aus', async () => {
        zeige();

        const hinweis = await screen.findByRole('region', { name: HINWEIS });
        expect(within(hinweis).getByText(FREIGABE)).toBeInTheDocument();
        expect(within(hinweis).getByRole('button', { name: 'Mehr zu: Ordner-Freigabe des ERP' })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: ANLEITUNG })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: FREIGEBEN })).not.toBeInTheDocument();
        expect(screen.queryByText(DIENST_HINWEIS)).not.toBeInTheDocument();
        // Der Ordner passt schon: keine Warnung, nur die Adresse fehlt noch.
        expect(screen.queryByText(ORDNER_WARNUNG, { exact: false })).not.toBeInTheDocument();
        expect(screen.getByRole('button', { name: EINTRAGEN })).toBeInTheDocument();
        // Gespeichert ist noch die alte Adresse: die Karte sagt, dass erst gespeichert werden muss.
        oeffne('Dateien am PC öffnen');
        expect(await screen.findByText(LAUNCHER_ERST_SPEICHERN, { exact: false })).toBeInTheDocument();
        expect(screen.queryByText(LAUNCHER_SATZ, { exact: false })).not.toBeInTheDocument();
    });

    it('erklärt am Info-Knopf Hintergrund und Wirkung', async () => {
        zeige();

        fireEvent.click(await screen.findByRole('button', { name: 'Mehr zu: Ordner-Freigabe des ERP' }));
        const erklaerung = screen.getByRole('dialog', { name: 'Ordner-Freigabe des ERP' });
        expect(erklaerung).toHaveTextContent('Das ERP-Paket bringt eine eigene Ordner-Freigabe mit.');
        expect(erklaerung).toHaveTextContent('nur im eigenen Tailscale-Netz erreichbar');
        expect(erklaerung).toHaveTextContent('Die tägliche Sicherung nimmt den Ordner automatisch mit.');
        expect(erklaerung).toHaveTextContent('Bereits hochgeladene Zeichnungen und Tabellen bleiben, wo sie sind');
    });

    it('trägt die Adresse per Klick ins Feld ein und zeigt danach „Eingetragen“', async () => {
        zeige();

        const feld = await screen.findByLabelText(FELD);
        expect(feld).toHaveValue(ALTE_ADRESSE);
        expect(screen.getByText('Danach speichern', { exact: false })).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: EINTRAGEN }));

        expect(feld).toHaveValue(FREIGABE);
        expect(feld).toHaveFocus();
        expect(screen.queryByRole('button', { name: EINTRAGEN })).not.toBeInTheDocument();
        expect(screen.getByText('Eingetragen')).toBeInTheDocument();
        // Eingetragen heißt noch nicht gespeichert: die Hilfsprogramm-Karte erinnert ans Speichern.
        oeffne('Dateien am PC öffnen');
        expect(await screen.findByText(ERST_SPEICHERN)).toBeInTheDocument();
        expect(gesendet).toBeNull();
        // Der Themenwechsel wirft die getippte Adresse nicht weg.
        oeffne('Ablageort');
        expect(await screen.findByLabelText(FELD)).toHaveValue(FREIGABE);
        expect(screen.getByText('Ungespeicherte Änderungen', { selector: '[role=status] *' })).toBeInTheDocument();
    });

    it('erkennt Adresse und Ordner auch mit anderer Schreibweise, Leerzeichen und Schrägstrich am Ende als eingetragen', async () => {
        antwort = { ...antwort, networkUrl: `  ${FREIGABE.toUpperCase()} `, pfad: ` ${FREIGABE_PFAD}/ ` };
        zeige();

        expect(await screen.findByText('Eingetragen')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: EINTRAGEN })).not.toBeInTheDocument();
    });

    it('schickt die übernommene Adresse beim Speichern mit', async () => {
        zeige();

        fireEvent.click(await screen.findByRole('button', { name: EINTRAGEN }));
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));

        await waitFor(() => expect(gesendet).toEqual({ pfad: FREIGABE_PFAD, networkUrl: FREIGABE }));
        expect(await screen.findByText('Alles gespeichert')).toBeInTheDocument();
        oeffne('Dateien am PC öffnen');
        // Jetzt ist genau die Adresse der Freigabe gespeichert: die Zugangsdaten kommen mit der Einrichtung.
        expect(await screen.findByText(LAUNCHER_SATZ, { exact: false })).toBeInTheDocument();
        expect(screen.queryByText(ERST_SPEICHERN)).not.toBeInTheDocument();
        expect(screen.queryByText(LAUNCHER_ERST_SPEICHERN, { exact: false })).not.toBeInTheDocument();
    });

    it('bietet bei abweichendem Ordner keinen Knopf an, sondern verweist an den Administrator', async () => {
        antwort = { ...antwort, pfad: 'C:\\Zeichnungen' };
        zeige();

        const hinweis = await screen.findByRole('region', { name: HINWEIS });
        expect(within(hinweis).getByText(ORDNER_WARNUNG, { exact: false })).toHaveTextContent(
            `Die Freigabe gibt den Ordner ${FREIGABE_PFAD} frei, das Programm legt Zeichnungen aber in C:\\Zeichnungen ab. `
            + 'So würden die Links ins Leere zeigen. Bitte den Administrator fragen: Er stellt die Freigabe auf den '
            + 'bisherigen Ordner um oder zieht die Dateien um.',
        );
        expect(within(hinweis).queryByRole('button', { name: /eintragen/ })).not.toBeInTheDocument();
        expect(within(hinweis).queryByText('Eingetragen')).not.toBeInTheDocument();

        // Der Ordner bleibt, wie er ist – auch beim Speichern.
        expect(screen.getByLabelText(ORDNER_SERVER)).toHaveValue('C:\\Zeichnungen');
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
        fireEvent.change(screen.getByLabelText(FELD), { target: { value: '\\\\BUERO-PC\\Neu' } });
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(gesendet).toEqual({ pfad: 'C:\\Zeichnungen', networkUrl: '\\\\BUERO-PC\\Neu' }));
    });

    it('zeigt auch bei schon eingetragener Adresse kein „Eingetragen“, solange der Ordner abweicht', async () => {
        antwort = { ...antwort, pfad: 'C:\\Zeichnungen', networkUrl: FREIGABE };
        zeige();

        const hinweis = await screen.findByRole('region', { name: HINWEIS });
        expect(within(hinweis).queryByText('Eingetragen')).not.toBeInTheDocument();
        expect(within(hinweis).getByText(ORDNER_WARNUNG, { exact: false })).toBeInTheDocument();
    });

    it('vergleicht nur die Adresse, wenn der Server keinen Ordner zur Freigabe meldet', async () => {
        antwort = { ...antwort, pfad: 'C:\\Zeichnungen', networkUrl: FREIGABE, containerFreigabePfad: null };
        zeige();

        const hinweis = await screen.findByRole('region', { name: HINWEIS });
        expect(within(hinweis).getByText('Eingetragen')).toBeInTheDocument();
        expect(within(hinweis).queryByText(ORDNER_WARNUNG, { exact: false })).not.toBeInTheDocument();
    });

    it('sperrt „Speichern“ mit Grund, solange kein Ordner eingetragen ist', async () => {
        zeige();
        fireEvent.change(await screen.findByLabelText(ORDNER_SERVER), { target: { value: ' ' } });
        expect(screen.getByText(/Trag einen Ordner ein/)).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
    });
});
