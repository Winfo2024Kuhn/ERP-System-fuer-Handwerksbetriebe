import type { ReactNode } from 'react';
import { Briefcase, Building2, Calendar, CalendarOff, Euro, GraduationCap, Phone, Trash2, User, type LucideIcon } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { ResturlaubUebertrag } from '../../components/mitarbeiter/ResturlaubUebertrag';
import { lohnAnzeige } from './lohnartEntwurf';
import type { Mitarbeiter } from './mitarbeiterTypen';

const datum = (wert: string) => new Date(wert).toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' });

// Nachtrag Abschnitt 6 (Task 7b): jede Zeile hier ist Flex-Item einer
// "flex items-center gap-3"-Reihe. Ohne min-w-0 behaelt das umschliessende
// <div> min-width: auto und wird nie schmaler als sein laengstes
// unteilbares Wort (E-Mail, Abteilungsname) -- die Reihe sprengt dann die
// Karte, OBWOHL der Wert selbst gar nicht ueberzulaufen scheint
// (scrollWidth == clientWidth des <p>, siehe kriterien.md "Layout: zwei
// Fallen, die kein Test von selbst findet"). Gleiches Muster wie
// KontaktZeile in features/lieferanten/LieferantKontaktSpalte.tsx und Kundeneditor.tsx:
// min-w-0 flex-1 am umschliessenden <div>, break-words am Wert. Auf ALLE
// Zeilen der Spalte angewandt, nicht nur auf E-Mail.
function InfoZeile({ symbol: Symbol, beschriftung, children, zusatz }: { symbol: LucideIcon; beschriftung: string; children: ReactNode; zusatz?: ReactNode }) {
    return (
        <div className="flex items-center gap-3">
            <Symbol className="w-4 h-4 text-slate-400 shrink-0" />
            <div className="min-w-0 flex-1">
                <p className="text-xs text-slate-500">{beschriftung}</p>
                <p className="text-sm font-medium break-words">{children}</p>
                {zusatz}
            </div>
        </div>
    );
}

function Abschnitt({ titel, erster, children }: { titel: string; erster?: boolean; children: ReactNode }) {
    return (
        <div className={erster ? undefined : 'pt-6 border-t border-slate-100'}>
            <h3 className="text-sm font-semibold text-slate-500 uppercase tracking-wider mb-3">{titel}</h3>
            {children}
        </div>
    );
}

interface Props {
    mitarbeiter: Mitarbeiter;
    /** Lohn-Recht (Admin, Geschäftsführer oder Abteilung mit „Darf Löhne & Lohnabrechnungen sehen“). */
    darfLohnSehen: boolean;
    /** Recht „Zeiterfassung sehen“ (null = wird geprüft). */
    darfZeiterfassung: boolean | null;
    /** Resturlaub festlegen und Mitarbeiter löschen nur Admins. */
    darfAendern: boolean;
    onLoeschen: () => void;
}

/** Rechte Spalte der Detailansicht: Persönliches, Kontakt, Qualifikation, Konditionen, Löschen. */
export function MitarbeiterSeitenInfo({ mitarbeiter: m, darfLohnSehen, darfZeiterfassung, darfAendern, onLoeschen }: Props) {
    const konditionLohn = lohnAnzeige(m);
    return (
        <div className="space-y-6">
            <Abschnitt titel="Persönliche Daten" erster>
                <div className="space-y-3">
                    <InfoZeile symbol={User} beschriftung="Voller Name">{m.vorname} {m.nachname}</InfoZeile>
                    <InfoZeile symbol={Calendar} beschriftung="Geburtsdatum">{m.geburtstag ? datum(m.geburtstag) : '-'}</InfoZeile>
                    <InfoZeile symbol={Building2} beschriftung="Abteilung(en)">{m.abteilungNames || '-'}</InfoZeile>
                    <InfoZeile symbol={Briefcase} beschriftung="Position">{m.positionName || '-'}</InfoZeile>
                    {m.austrittsdatum && <InfoZeile symbol={CalendarOff} beschriftung="Austrittsdatum">{datum(m.austrittsdatum)}</InfoZeile>}
                </div>
            </Abschnitt>

            <Abschnitt titel="Kontakt">
                <div className="space-y-3">
                    <InfoZeile symbol={User} beschriftung="E-Mail">{m.email || '-'}</InfoZeile>
                    <InfoZeile symbol={Phone} beschriftung="Mobiltelefon">{m.telefon || '-'}</InfoZeile>
                    <InfoZeile symbol={Phone} beschriftung="Festnetz">{m.festnetz || '-'}</InfoZeile>
                    <InfoZeile symbol={User} beschriftung="Adresse">
                        {m.strasse || ''}<br />
                        {m.plz || ''} {m.ort || ''}
                    </InfoZeile>
                </div>
            </Abschnitt>

            <Abschnitt titel="Qualifikation">
                <InfoZeile symbol={GraduationCap} beschriftung="Stufe">{m.qualifikation || '-'}</InfoZeile>
            </Abschnitt>

            <Abschnitt titel="Konditionen">
                <div className="space-y-3">
                    {/* Lohn nur mit Lohn-Recht; der Server liefert ihn anderen leer. */}
                    {darfLohnSehen && (
                        <InfoZeile
                            symbol={Euro}
                            beschriftung={konditionLohn.beschriftung}
                            zusatz={m.keineVerkaufbarenStunden && <p className="text-xs text-slate-500">Büro, keine verkaufbaren Stunden</p>}
                        >
                            {konditionLohn.wert}
                        </InfoZeile>
                    )}
                    <InfoZeile symbol={Calendar} beschriftung="Jahresurlaub">{m.jahresUrlaub ? `${m.jahresUrlaub} Tage` : '-'}</InfoZeile>
                    {/* Urlaubsdaten sind Zeiterfassung: nur mit diesem Recht; die Geschäftsführung führt kein Urlaubskonto. */}
                    {darfZeiterfassung === true && !m.istGeschaeftsfuehrer && (
                        <div className="pl-7">
                            <ResturlaubUebertrag key={m.id} mitarbeiterId={m.id} darfAendern={darfAendern} />
                        </div>
                    )}
                </div>
            </Abschnitt>

            {darfAendern && (
                <div className="pt-6 border-t border-slate-100">
                    <Button
                        variant="ghost"
                        className="w-full text-red-600 hover:text-red-700 hover:bg-red-50 justify-start"
                        onClick={onLoeschen}
                    >
                        <Trash2 className="w-4 h-4 mr-2" /> Mitarbeiter löschen
                    </Button>
                </div>
            )}
        </div>
    );
}
