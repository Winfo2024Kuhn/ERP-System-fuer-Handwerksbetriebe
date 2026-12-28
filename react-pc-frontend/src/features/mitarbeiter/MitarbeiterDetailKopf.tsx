import { ArrowLeft, Loader2, QrCode, User } from 'lucide-react';
import { Button } from '../../components/ui/button';
import type { Mitarbeiter } from './mitarbeiterTypen';

interface Props {
    mitarbeiter: Mitarbeiter;
    /** Nur Admins und der Mitarbeiter selbst sehen QR-Code und Code. */
    darfAnmeldeCodeSehen: boolean;
    /** Mitarbeiter ändern nur Admins; alle anderen sehen statt „Bearbeiten“ den Hinweis. */
    darfAendern: boolean;
    codeWirdErstellt: boolean;
    onQrCode: () => void;
    onCodeErstellen: () => void;
    onZurueck: () => void;
    onBearbeiten: () => void;
}

/** Seitenkopf der Mitarbeiter-Detailansicht mit QR-Code, Zurück und Bearbeiten. */
export function MitarbeiterDetailKopf({ mitarbeiter, darfAnmeldeCodeSehen, darfAendern, codeWirdErstellt, onQrCode, onCodeErstellen, onZurueck, onBearbeiten }: Props) {
    return (
        <div className="flex flex-col md:flex-row justify-between gap-4 md:items-end mb-8">
            {/* min-w-0 + break-words (Task 12, zweiter Mechanismus): dieses div
                ist ab md: Flex-Item der Reihe daneben (Knopfblock) und behaelt
                sonst min-width: auto -- ein langer Nachname/Abteilungsname
                wuerde die <h1> ueber den Knopfblock hinausschieben, exakt wie
                beim Projekt-/Anfrage-/Kunde-Kopf. */}
            <div className="min-w-0">
                <p className="text-sm font-semibold text-rose-600 uppercase tracking-wide">
                    Stammdaten
                </p>
                <h1 className="text-3xl font-bold text-slate-900 uppercase break-words">
                    {mitarbeiter.nachname}, {mitarbeiter.vorname}
                </h1>
                <p className="text-slate-500 mt-1 break-words">
                    {mitarbeiter.abteilungNames || 'Keine Abteilung zugewiesen'}
                </p>
                {!darfAendern && (
                    <p className="mt-1 text-sm text-slate-600">Du kannst hier nur ansehen. Ändern können das nur Admins.</p>
                )}
            </div>
            <div className="flex gap-2 shrink-0">
                {darfAnmeldeCodeSehen && mitarbeiter.hatAnmeldeCode && (
                    <Button
                        variant="outline"
                        onClick={onQrCode}
                        className="border-rose-200 text-rose-600 hover:bg-rose-50"
                    >
                        <QrCode className="w-4 h-4 mr-2" /> QR-Code
                    </Button>
                )}
                {darfAnmeldeCodeSehen && !mitarbeiter.hatAnmeldeCode && (
                    <Button
                        variant="outline"
                        onClick={onCodeErstellen}
                        disabled={codeWirdErstellt}
                        className="border-rose-200 text-rose-600 hover:bg-rose-50"
                    >
                        {codeWirdErstellt ? <Loader2 className="w-4 h-4 mr-2 motion-safe:animate-spin" /> : <QrCode className="w-4 h-4 mr-2" />}
                        Code erstellen
                    </Button>
                )}
                <Button variant="outline" onClick={onZurueck}>
                    <ArrowLeft className="w-4 h-4 mr-2" /> Zurück
                </Button>
                {darfAendern && (
                    <Button
                        className="bg-rose-600 text-white hover:bg-rose-700"
                        onClick={onBearbeiten}
                    >
                        <User className="w-4 h-4 mr-2" /> Bearbeiten
                    </Button>
                )}
            </div>
        </div>
    );
}
