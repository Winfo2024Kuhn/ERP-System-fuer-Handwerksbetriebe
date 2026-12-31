import { useId } from 'react';
import { Button } from '../ui/button';
import { Dialog, DialogHeader, DialogTitle, DialogFooter } from '../ui/dialog';

// Es gibt keine Route für Markdown aus docs/. Deshalb lebt der Text hier und in
// docs/KASSE_ANLEITUNG.md (für Entwickler und Steuerberater), mit denselben Überschriften.
// Inhaltliche Änderungen immer in beiden nachziehen.
const abschnitte = [
    {
        titel: 'Was gehört ins Kassenbuch',
        text: 'Hier steht jede Bewegung von Bargeld: Geld von Kunden, bar bezahlte Ausgaben, Geld von der Bank und eigenes Geld. Was mit EC-Karte oder Überweisung bezahlt ist, gehört auf die Seite „Belege“ und ändert das Bargeld nicht. Trag Bargeld sofort ein, damit der angezeigte Bestand zur Kasse passt.',
    },
    {
        titel: 'Bons vom Handy',
        text: 'Gescannte Bar-Bons warten oben auf der Seite „Kasse“, bis du sie prüfst. Erst danach zieht das Programm den Betrag vom Bestand ab. War der Bon doch nicht bar bezahlt, stellst du das beim Prüfen um. Er wartet dann auf der Seite „Belege“.',
    },
    {
        titel: 'Was in einer Zeile steht',
        text: 'Jede Zeile zeigt Datum, wofür das Geld war, Einnahme oder Ausgabe und den Bestand danach. Vor dem Monatsabschluss steht die Nummer in Klammern, beim Abschluss wird sie fest. Ein Klick auf die Zeile zeigt den Beleg. Die Suche blendet Zeilen aus, die Summen gelten weiter für den ganzen Monat.',
    },
    {
        titel: 'Wenn kein Bon da ist',
        text: 'Wähl „Kein Bon da“ und schreib dazu, warum. Das Programm schreibt damit einen Ersatzbeleg, auch Eigenbeleg genannt. Die Mehrwertsteuer bekommst du ohne Bon nicht zurück.',
    },
    {
        titel: 'Die Kasse darf nie unter null',
        text: 'Du kannst nur Bargeld ausgeben, das in der Kasse liegt. Fehlt etwas, sagt dir das Programm, wie viel. Trag dann zuerst ein, was wirklich passiert ist: „Geld von der Bank geholt“ oder „Eigenes Geld eingelegt“. Beides steht unter „Weitere“.',
    },
    {
        titel: 'Ehegattengehalt',
        text: 'Wer das Gehalt bekommt, wie und an welchem Tag, stellst du unter „Weitere“, „Kassen-Einstellungen“ ein. Den Betrag stellst du nur beim Mitarbeiter ein: fester Monatslohn oder Minijob-Grenze. Am Stichtag erinnert dich das Programm. Gebucht wird erst, wenn du bestätigst, dass das Geld übergeben oder überwiesen ist. Bei Bargeld druckst du die Lohnquittung, lässt sie unterschreiben und hängst ein Foto an die Buchung. Eine Überweisung steht nicht im Kassenbuch, dort ist der Kontoauszug der Nachweis. Hast du in einem Monat anders gezahlt als eingestellt, stellst du es beim Eintragen für diesen Monat um. Das Finanzamt erkennt das Gehalt nur an, wenn es wirklich und jeden Monat pünktlich gezahlt wird.',
    },
    {
        titel: 'Kasse zählen und Monat abschließen',
        text: 'Der Monatsabschluss führt dich durch drei Schritte: Offenes klären, Kasse zählen, abschließen. Offen sind alle ungeprüften Belege des Monats, auch die, die nicht bar bezahlt sind, und alle Belege ohne Datum. Danach haben die Belege ihre feste Nummer, Datum und Betrag lassen sich nicht mehr ändern. „Kasse zählen“ geht auch jederzeit zwischendurch.',
    },
    {
        titel: 'Falsch gebucht, was jetzt',
        text: 'Ist die Buchung noch nicht fest, klick sie an und wähl „Bearbeiten“. Steht „Fest gebucht“ dabei, stornierst du sie mit einem Grund: Eine Gegenbuchung hebt den Betrag auf, das Original bleibt sichtbar und heißt dann „Storniert“. Trag danach die richtige Buchung ein, falls sie noch fehlt.',
    },
    {
        titel: 'Was der Steuerberater bekommt',
        text: 'Das Paket gibt es auf der Seite „Belege“ unter „Für den Steuerberater“. Es enthält die Buchungen als DATEV-Datei und die Belege dazu. DATEV ist ein verbreitetes Programm in Steuerkanzleien. Dateien, die du später an eine Buchung hängst, sind nicht dabei. Das Fenster zeigt vorher, was noch fehlt.',
    },
];

export function KasseAnleitungDialog({ onClose }: { onClose: () => void }) {
    const titelId = useId();
    return <Dialog open onOpenChange={offen => { if (!offen) onClose(); }} aria-labelledby={titelId}
        className="w-full max-w-3xl min-w-0 gap-5">
        <DialogHeader className="pr-8 text-left"><DialogTitle id={titelId} className="leading-snug text-slate-900">
            So funktioniert die Kasse
        </DialogTitle></DialogHeader>
        <div className="min-h-0 min-w-0 space-y-5 overflow-y-auto pr-2">
            {abschnitte.map(abschnitt => <section key={abschnitt.titel} className="min-w-0">
                <h4 className="font-semibold text-slate-900 break-words">{abschnitt.titel}</h4>
                <p className="mt-1 text-sm leading-relaxed text-slate-600 break-words">{abschnitt.text}</p>
            </section>)}
        </div>
        <DialogFooter><Button size="sm" onClick={onClose}>Schließen</Button></DialogFooter>
    </Dialog>;
}
