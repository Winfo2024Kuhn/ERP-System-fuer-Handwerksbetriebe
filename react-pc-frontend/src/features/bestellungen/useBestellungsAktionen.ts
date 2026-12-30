import { useState } from 'react';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { RUECKGAENGIG_MS } from '../../lib/rueckgaengig';
import { TeilFehler, holeZurueck, legeAb, nochNichtAbgelegt } from './ablegenApi';
import { belegTitel } from './kettenLinieLogik';
import type { DokumentenKette, KetteDokument } from './ketteTypen';
import { dokumentAbhaengen, rechnungVerknuepfen, rueckfrage } from './rechnungsVorschlag';
import type { Uebersicht } from './useUebersicht';

/** Rückfrage und Meldung für „Alle ablegen“. */
export interface SammelText { titel: string; frage: string; erfolg: string }

const lieferantVon = (kette: DokumentenKette) => kette.lieferantName || 'unbekanntem Lieferanten';

/**
 * Was sich an Bestellungen ändern lässt: ablegen, zurückholen, Rechnung zuordnen, Beleg abhängen.
 * `listen` verstecken Abgelegtes sofort; `neuLaden` holt danach überall den echten Stand.
 */
export function useBestellungsAktionen(listen: Uebersicht[], neuLaden: () => void) {
    const toast = useToast();
    const confirm = useConfirm();
    const [beschaeftigt, setBeschaeftigt] = useState<ReadonlySet<string>>(() => new Set());
    const [sammelLaeuft, setSammelLaeuft] = useState(false);

    const markiere = (id: string, laeuft: boolean) => setBeschaeftigt(vorher => {
        const neu = new Set(vorher);
        if (laeuft) neu.add(id);
        else neu.delete(id);
        return neu;
    });

    /** Führt etwas für eine Karte aus: sperrt sie so lange, meldet Fehler, lädt nach Erfolg neu. Liefert, ob es geklappt hat. */
    const fuerKarte = async (id: string, tun: () => Promise<void>, erfolg: string, ersatzFehler: string) => {
        markiere(id, true);
        try {
            await tun();
            toast.success(erfolg);
            neuLaden();
            return true;
        } catch (err) {
            toast.error(fehlerText(err, ersatzFehler));
            if (err instanceof TeilFehler) neuLaden();
            return false;
        } finally {
            markiere(id, false);
        }
    };

    const ablegenRueckgaengig = async (kettenIds: string[], dokumentIds: number[]) => {
        try {
            await holeZurueck(dokumentIds);
            listen.forEach(l => l.zeigeWieder(kettenIds));
        } catch (err) {
            toast.error(fehlerText(err, 'Zurückholen hat nicht geklappt. Versuch es noch einmal.'));
        }
        neuLaden();
    };

    const ablegenOhneFrage = async (ketten: DokumentenKette[], erfolg: string) => {
        const kettenIds = ketten.map(k => k.id);
        const dokumentIds = nochNichtAbgelegt(ketten);
        listen.forEach(l => l.verstecke(kettenIds));
        try {
            await legeAb(dokumentIds);
            listen.forEach(l => l.bestaetige(kettenIds));
            toast.success(erfolg, {
                aktion: { label: 'Rückgängig', onClick: () => void ablegenRueckgaengig(kettenIds, dokumentIds) },
                dauerMs: RUECKGAENGIG_MS,
            });
        } catch (err) {
            listen.forEach(l => l.zeigeWieder(kettenIds));
            toast.error(fehlerText(err, 'Ablegen hat nicht geklappt. Versuch es noch einmal.'));
        }
        neuLaden();
    };

    return {
        beschaeftigt,
        sammelLaeuft,
        ablegen: (kette: DokumentenKette) => void ablegenOhneFrage([kette], `Bestellung von ${lieferantVon(kette)} abgelegt.`),
        alleAblegen: async (ketten: DokumentenKette[], text: SammelText) => {
            if (!(await confirm({ title: text.titel, message: text.frage, confirmLabel: 'Ablegen', variant: 'warning' }))) return;
            setSammelLaeuft(true);
            await ablegenOhneFrage(ketten, text.erfolg);
            setSammelLaeuft(false);
        },
        zurueckholen: (kette: DokumentenKette) => fuerKarte(
            kette.id,
            () => holeZurueck(kette.dokumente.filter(d => d.ausgeblendet).map(d => d.id)),
            `Bestellung von ${lieferantVon(kette)} zurückgeholt.`,
            'Zurückholen hat nicht geklappt. Versuch es noch einmal.',
        ),
        rechnungZuordnen: async (kette: DokumentenKette) => {
            const vorschlag = kette.rechnungsVorschlag;
            if (!vorschlag) return;
            const frage = rueckfrage(vorschlag);
            if (frage && !(await confirm(frage))) return;
            const nummer = vorschlag.rechnung.dokumentNummer;
            await fuerKarte(kette.id, () => rechnungVerknuepfen(vorschlag.bestellDokumentId, vorschlag.rechnung.id),
                nummer ? `Rechnung ${nummer} zugeordnet.` : 'Rechnung zugeordnet.', 'Rechnung konnte nicht zugeordnet werden.');
        },
        abhaengen: async (kette: DokumentenKette, dokument: KetteDokument) => {
            const ja = await confirm({
                title: 'Beleg abhängen?',
                message: `${belegTitel(dokument)} wird von der Bestellung gelöst und nicht mehr automatisch zugeordnet.`,
                confirmLabel: 'Abhängen',
                variant: 'warning',
            });
            if (!ja) return;
            await fuerKarte(kette.id, async () => { await dokumentAbhaengen(dokument.id); },
                `${belegTitel(dokument)} abgehängt.`, 'Der Beleg konnte nicht abgehängt werden.');
        },
    };
}
