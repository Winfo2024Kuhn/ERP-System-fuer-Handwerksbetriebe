import { Building2, Calendar, Plus, User } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import type { Mitarbeiter } from './mitarbeiterTypen';

interface Props {
    mitarbeiter: Mitarbeiter[];
    onNeu: () => void;
    onOeffnen: (m: Mitarbeiter) => void;
}

/** Übersicht aller Mitarbeiter als Karten mit Seitenkopf und „Neu“. */
export function MitarbeiterUebersicht({ mitarbeiter, onNeu, onOeffnen }: Props) {
    return (
        <div className="space-y-6">
            <div className="flex flex-col md:flex-row justify-between gap-4 md:items-end mb-8">
                <div>
                    <p className="text-sm font-semibold text-rose-600 uppercase tracking-wide">
                        Stammdaten
                    </p>
                    <h1 className="text-3xl font-bold text-slate-900 uppercase">
                        MITARBEITER
                    </h1>
                    <p className="text-slate-500 mt-1">
                        Verwaltung der Mitarbeiter und Dokumente
                    </p>
                </div>
                <div className="flex gap-2">
                    <Button
                        className="bg-rose-600 text-white hover:bg-rose-700"
                        onClick={onNeu}
                    >
                        <Plus className="w-4 h-4 mr-2" /> Neu
                    </Button>
                </div>
            </div>

            {/* 2xl:grid-cols-4 nachgezogen (Design-Review-Nachbesserung 1,
                Abschnitt 10): die Mitarbeiter-Uebersicht war die einzige der
                fuenf Uebersichten, die bei 1536/1920 bei drei Karten blieb,
                waehrend Projekt/Anfrage/Kunde/Lieferant auf vier gehen --
                dieselbe Rezeptur wie dort. */}
            <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4 gap-6">
                {mitarbeiter.map((m) => <MitarbeiterKarte key={m.id} m={m} onOeffnen={() => onOeffnen(m)} />)}
            </div>
        </div>
    );
}

function MitarbeiterKarte({ m, onOeffnen }: { m: Mitarbeiter; onOeffnen: () => void }) {
    return (
        <Card
            className="p-6 cursor-pointer hover:border-rose-200 transition-colors group"
            onClick={onOeffnen}
        >
            <div className="flex items-start justify-between mb-4">
                <div className="w-10 h-10 rounded-full bg-rose-100 flex items-center justify-center text-rose-600 border border-rose-200 group-hover:bg-rose-600 group-hover:text-white transition-colors">
                    <User className="w-5 h-5" />
                </div>
            </div>
            {/* Task 12 (Bekannte Stelle, Code-Review Abschnitt 7):
                Zeichen fuer Zeichen das Muster, das Task 11 in der
                Kundenkarte repariert hat -- <h3> ohne break-words,
                darunter ein anonymes Flex-Item ohne min-w-0 und ein
                Icon ohne shrink-0. */}
            {/* Zwei bewusste Zeilen statt "Nachname, Vorname" (Nacharbeit
                Abschnitt 9, Design-Review Abschnitt 8, Hinweis 2): bei einem
                39-Zeichen-Nachnamen passte "Nachname," gerade noch in eine
                Zeile, das Komma aber nicht mehr -- break-words brach direkt
                davor, die zweite Zeile begann mit ", Bernhardine". Mit zwei
                festen Zeilen haengt das Komma immer am Nachnamen, unabhaengig
                von der Laenge.
                Komma ganz gestrichen (Abschnitt 10, Design-Review Abschnitt 9,
                Hinweis 2): blieb es im selben Span wie der Nachname, konnte es bei
                einem die Zeile exakt ausfuellenden Nachnamen immer noch allein in
                eine eigene Zeile rutschen (gemessen: zweiter Zeilenkasten 5px
                breit, 28px tiefer) -- der Fix hatte das Problem nur verschoben.
                Zwei bewusste Zeilen ohne Trennzeichen brauchen kein Komma.
                Leerzeichen-Trennzeichen (JSX-Ausdruck) zwischen den Spans
                ergaenzt (Design-Review-Nachbesserung 1, Abschnitt 10): sichtbar
                aendert sich nichts (der Leerraum zwischen zwei block-Elementen
                erzeugt keine eigene Zeile), aber textContent liest sich jetzt
                als "Nachname Vorname" statt "NachnameVorname" -- wichtig fuers
                Vorlesen per Screenreader und fuers Kopieren des Namens. */}
            <h3 className="text-lg font-bold text-slate-900 mb-1 break-words">
                <span className="block">{m.nachname}</span>{' '}
                <span className="block">{m.vorname}</span>
            </h3>
            {m.abteilungNames && (
                <p className="text-sm text-rose-600 font-medium mb-2 flex items-center gap-1">
                    <Building2 className="w-3 h-3 shrink-0" />
                    <span className="min-w-0 break-words">{m.abteilungNames}</span>
                </p>
            )}
            <div className="flex items-center gap-4 text-sm text-slate-600">
                {m.geburtstag && (
                    <span className="flex items-center gap-1">
                        <Calendar className="w-3 h-3" />
                        {new Date(m.geburtstag).toLocaleDateString()}
                    </span>
                )}
                {m.jahresUrlaub && (
                    <span className="flex items-center gap-1 text-rose-600 bg-rose-50 px-2 py-0.5 rounded text-xs font-medium border border-rose-100">
                        <Calendar className="w-3 h-3" />
                        {m.jahresUrlaub} Tage Urlaub
                    </span>
                )}
            </div>
        </Card>
    );
}
