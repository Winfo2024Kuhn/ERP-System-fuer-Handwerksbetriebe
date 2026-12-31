import { useState, type ReactNode } from 'react';
import { useAktiveMitarbeiter } from '../../features/mitarbeiter/aktiveMitarbeiter';
import { BuchungsDialog } from '../../features/kasse/buchen/BuchungsDialog';
import { FormFeld } from '../../features/kasse/buchen/FormFeld';
import { ladeEinstellung, speichereEinstellung } from '../../features/kasse/kasseApi';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { fehlerText } from '../../lib/apiFehler';
import { MONATSNAMEN } from '../../lib/datum';
import { validateNumberDrafts } from '../../lib/numberDrafts';
import { formatDecimalInput } from '../../lib/numberInput';
import type { KasseEinstellung, Sachkonto } from '../../types';
import { DecimalInput } from '../ui/decimal-input';
import { Input } from '../ui/input';
import { LadeAnzeige, VerbindungsHinweis } from '../ui/lade-anzeige';
import { Select } from '../ui/select-custom';
import { useToast } from '../ui/toast';
import { EhegattengehaltAbschnitt } from './EhegattengehaltAbschnitt';
import { pruefeEhegattengehalt } from './ehegattengehaltRegeln';

interface Props {
    sachkonten: Sachkonto[];
    onClose: () => void;
    onSaved: () => void;
}

/** Kassen-Einstellungen. Lässt sich der Stand nicht laden, gibt es nichts zu speichern. */
export function KasseEinstellungenDialog(props: Props) {
    const toast = useToast();
    const { daten, fehler, neuLaden } = useGeladeneDaten('einstellung', ladeEinstellung, toast.error);
    if (daten) return <Formular {...props} gespeichert={daten} />;
    return (
        <BuchungsDialog titel="Kassen-Einstellungen" grund="Die Einstellungen sind noch nicht geladen." speichert={false} ungespeichert={false} onSpeichern={() => undefined} onClose={props.onClose}>
            {fehler ? <VerbindungsHinweis text={fehler} onErneut={neuLaden} /> : <LadeAnzeige text="Einstellungen werden geladen" onErneut={neuLaden} />}
        </BuchungsDialog>
    );
}

const nurZiffern = (wert: string | null | undefined, max: number) => !wert || new RegExp(`^\\d{1,${max}}$`).test(wert);

function Formular({ gespeichert, sachkonten, onClose, onSaved }: Props & { gespeichert: KasseEinstellung }) {
    const toast = useToast();
    const personen = useAktiveMitarbeiter();
    const [e, setE] = useState(gespeichert);
    const [minimum, setMinimum] = useState(formatDecimalInput(gespeichert.mindestbestand ?? 0));
    const [tag, setTag] = useState(gespeichert.ehegattengehaltTag == null ? '' : String(gespeichert.ehegattengehaltTag));
    const [start] = useState({ minimum, tag });
    const [speichert, setSpeichert] = useState(false);
    const update = (teil: Partial<KasseEinstellung>) => setE((alt) => ({ ...alt, ...teil }));

    const zahlen = validateNumberDrafts({ minimum, tag: e.ehegattengehaltAktiv ? tag : '' }, {
        minimum: { label: 'Mindestbestand', required: true, min: 0, maxDecimalPlaces: 2 },
        tag: { label: 'Tag des Monats', required: e.ehegattengehaltAktiv, integer: true, min: 1, max: 28 },
    });
    const ziffern = (wert: string | null | undefined, max: number) => nurZiffern(wert, max) ? null : `Nur Ziffern, höchstens ${max} Stellen.`;
    const falsch = { berater: ziffern(e.datevBeraternummer, 7), mandant: ziffern(e.datevMandantennummer, 5), kasse: ziffern(e.kassenkontoNummer, 8), bank: ziffern(e.bankkontoNummer, 8) };
    const grund = !zahlen.valid ? zahlen.message
        : Object.values(falsch).some(Boolean) ? 'Bei einer Nummer stimmt etwas nicht. Der Hinweis steht am Feld.'
        : pruefeEhegattengehalt({ aktiv: e.ehegattengehaltAktiv, mitarbeiterId: e.ehegattengehaltMitarbeiterId ?? null, mitarbeiter: personen.mitarbeiter });

    const speichern = () => {
        if (!zahlen.valid) return;
        setSpeichert(true);
        speichereEinstellung({
            mindestbestand: zahlen.values.minimum,
            ehegattengehaltAktiv: e.ehegattengehaltAktiv,
            ehegattengehaltTag: e.ehegattengehaltAktiv ? zahlen.values.tag : e.ehegattengehaltTag ?? null,
            ehegattengehaltMitarbeiterId: e.ehegattengehaltMitarbeiterId ?? null,
            ehegattengehaltZahlweg: e.ehegattengehaltZahlweg ?? 'BAR',
            privateinlageSachkontoId: e.privateinlageSachkontoId ?? null,
            datevBeraternummer: e.datevBeraternummer ?? null,
            datevMandantennummer: e.datevMandantennummer ?? null,
            wirtschaftsjahrBeginnMonat: e.wirtschaftsjahrBeginnMonat ?? 1,
            kassenkontoNummer: e.kassenkontoNummer ?? '1000',
            bankkontoNummer: e.bankkontoNummer ?? '1200',
        }).then(
            () => { toast.success('Kassen-Einstellungen gespeichert.'); onSaved(); },
            (err: unknown) => { setSpeichert(false); toast.error(fehlerText(err, 'Die Kassen-Einstellungen konnten nicht gespeichert werden.')); },
        );
    };

    const privatkonten = sachkonten.filter((s) => s.kontoTyp === 'PRIVAT').sort((a, b) => a.sortierung - b.sortierung);
    const nummer = (titel: string, feld: 'datevBeraternummer' | 'datevMandantennummer' | 'kassenkontoNummer' | 'bankkontoNummer', max: number, hinweis: string | null, platzhalter?: string) => (
        <FormFeld titel={titel} hinweis={hinweis}>
            <Input aria-label={titel} inputMode="numeric" maxLength={max} placeholder={platzhalter} value={e[feld] ?? ''} aria-invalid={hinweis !== null} onChange={(ev) => update({ [feld]: ev.target.value })} />
        </FormFeld>
    );

    return (
        <BuchungsDialog titel="Kassen-Einstellungen" grund={grund} speichert={speichert} ungespeichert={e !== gespeichert || minimum !== start.minimum || tag !== start.tag} onSpeichern={speichern} onClose={onClose}>
            <Abschnitt titel="Bargeld">
                <FormFeld titel="Mindestbestand (€)" hinweis="So viel Bargeld soll immer in der Kasse bleiben. Buchungen darunter lässt das Programm nicht zu.">
                    <DecimalInput nullBehalten aria-label="Mindestbestand (€)" value={minimum} onChange={setMinimum} />
                </FormFeld>
                <FormFeld titel="Konto für eigenes Geld" zusatz="freiwillig" hinweis="Darauf bucht das Programm, wenn du eigenes Geld in die Kasse legst.">
                    <Select aria-label="Konto für eigenes Geld" value={e.privateinlageSachkontoId != null ? String(e.privateinlageSachkontoId) : ''} onChange={(v) => update({ privateinlageSachkontoId: v ? Number(v) : null })} placeholder="Kein Konto"
                        options={[{ value: '', label: 'Kein Konto' }, ...privatkonten.map((s) => ({ value: String(s.id), label: `${s.nummer ? `${s.nummer} ` : ''}${s.bezeichnung}` }))]} />
                </FormFeld>
            </Abschnitt>
            <EhegattengehaltAbschnitt einstellung={e} gespeichert={gespeichert} mitarbeiter={personen.mitarbeiter} laedt={personen.laedt} tag={tag} onTag={setTag} onChange={update} />
            <Abschnitt titel="Für den Steuerberater" text="Diese Angaben stehen in der DATEV-Datei, die dein Steuerberater bekommt. Wenn du sie nicht kennst, frag ihn. Der Export geht auch ohne.">
                <div className="grid gap-4 sm:grid-cols-2">
                    {nummer('Beraternummer', 'datevBeraternummer', 7, falsch.berater, 'z. B. 1234567')}
                    {nummer('Mandantennummer', 'datevMandantennummer', 5, falsch.mandant, 'z. B. 54321')}
                </div>
                <FormFeld titel="Wirtschaftsjahr beginnt im" hinweis="Bei den meisten Betrieben ist das der Januar.">
                    <Select aria-label="Wirtschaftsjahr beginnt im" value={String(e.wirtschaftsjahrBeginnMonat ?? 1)} onChange={(v) => update({ wirtschaftsjahrBeginnMonat: Number(v) })} options={MONATSNAMEN.map((label, i) => ({ value: String(i + 1), label }))} />
                </FormFeld>
                <div className="grid gap-4 sm:grid-cols-2">
                    {nummer('Kassenkonto', 'kassenkontoNummer', 8, falsch.kasse, '1000')}
                    {nummer('Bankkonto', 'bankkontoNummer', 8, falsch.bank, '1200')}
                </div>
                <p className="text-sm text-slate-600">Üblich sind 1000 und 1200 (Kontenrahmen SKR03). Ändere sie nur, wenn dein Steuerberater andere Nummern nutzt.</p>
            </Abschnitt>
        </BuchungsDialog>
    );
}

function Abschnitt({ titel, text, children }: { titel: string; text?: string; children: ReactNode }) {
    return (
        <section className="space-y-4 border-t border-slate-200 pt-5 first:border-t-0 first:pt-0">
            <div><h4 className="font-semibold text-slate-900">{titel}</h4>{text && <p className="mt-1 text-sm text-slate-600">{text}</p>}</div>
            {children}
        </section>
    );
}
