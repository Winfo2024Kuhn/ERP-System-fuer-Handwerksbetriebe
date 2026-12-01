import { Check, Copy, Download, Loader2, QrCode, RefreshCw } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { MITARBEITER_API, type Mitarbeiter } from './mitarbeiterTypen';
import type { AnmeldeCode } from './useAnmeldeCode';

interface Props {
    offen: boolean;
    onOffen: (offen: boolean) => void;
    mitarbeiter: Mitarbeiter | null;
    code: AnmeldeCode;
}

/** QR-Code und Code zum Abtippen für die Anmeldung in der Zeiterfassungs-App. */
export function QrCodeDialog({ offen, onOffen, mitarbeiter, code }: Props) {
    return (
        <Dialog open={offen} onOpenChange={onOffen}>
            <DialogContent className="sm:max-w-md">
                <DialogHeader>
                    <DialogTitle className="flex items-center gap-2">
                        <QrCode className="w-5 h-5 text-rose-600" />
                        Zeiterfassungs-QR-Code
                    </DialogTitle>
                </DialogHeader>
                <div className="flex flex-col items-center py-6">
                    <p className="text-sm text-slate-500 mb-4 text-center">
                        {mitarbeiter?.vorname} {mitarbeiter?.nachname}
                    </p>
                    {mitarbeiter?.loginToken ? (
                        <>
                            <div className="bg-white p-4 rounded-lg border border-slate-200 shadow-sm">
                                <img
                                    src={`${MITARBEITER_API}/${mitarbeiter.id}/qr-code?width=250&height=250`}
                                    alt="QR-Code für Zeiterfassung"
                                    className="w-[250px] h-[250px]"
                                />
                            </div>
                            <div className="mt-5 w-full max-w-sm">
                                <p className="text-xs font-semibold uppercase tracking-wide text-slate-500 mb-1.5">
                                    Code zum Abtippen
                                </p>
                                <div className="flex items-center gap-2 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2">
                                    <code className="flex-1 select-all break-all font-mono text-sm text-slate-900">
                                        {mitarbeiter.loginToken}
                                    </code>
                                    <Button
                                        variant="ghost"
                                        size="sm"
                                        onClick={() => void code.kopieren(mitarbeiter.loginToken!)}
                                        aria-label="Code kopieren"
                                        title="Code kopieren"
                                        className="shrink-0"
                                    >
                                        {code.kopiert
                                            ? <Check className="w-4 h-4" />
                                            : <Copy className="w-4 h-4" />}
                                    </Button>
                                </div>
                                <p className="text-xs text-slate-500 mt-1.5">
                                    Klappt das Scannen nicht? In der App auf „Token manuell eingeben“ tippen und diesen Code eingeben.
                                </p>
                            </div>
                        </>
                    ) : (
                        <div className="text-center text-slate-500 py-8">
                            <QrCode className="w-16 h-16 mx-auto mb-3 text-slate-300" />
                            <p>Kein Token vorhanden</p>
                        </div>
                    )}
                    <p className="text-xs text-slate-400 mt-4 text-center max-w-sm">
                        Mit diesem QR-Code kann sich der Mitarbeiter einmalig in der Zeiterfassungs-App anmelden.
                    </p>
                </div>
                <DialogFooter className="flex-col sm:flex-row gap-2">
                    <Button
                        variant="outline"
                        onClick={() => void code.ersetzen()}
                        disabled={code.erneuert}
                        className="w-full sm:w-auto"
                    >
                        {code.erneuert ? (
                            <Loader2 className="w-4 h-4 mr-2 animate-spin" />
                        ) : (
                            <RefreshCw className="w-4 h-4 mr-2" />
                        )}
                        Neu generieren
                    </Button>
                    <Button
                        onClick={code.herunterladen}
                        className="w-full sm:w-auto bg-rose-600 text-white hover:bg-rose-700"
                    >
                        <Download className="w-4 h-4 mr-2" />
                        Herunterladen
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
