import { useId, type FormEvent } from 'react';
import { Loader2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { KOSTENSTELLEN_TYP_OPTIONS, type KostenstellenTyp } from './kostenstellenTypen';
import type { KostenstelleDialogStand } from './useKostenstelleDialog';

const ART_HINWEIS: Record<KostenstellenTyp, string> = {
    GEMEINKOSTEN: 'Wird als Fixkosten für die Gemeinkostenberechnung verwendet.',
    LAGER: 'Wird als Investition gewertet (keine echten Kosten).',
    PROJEKT: 'Kosten werden dem jeweiligen Projekt zugeordnet.',
    SONSTIG: 'Sonstige Kostenzuordnung.',
};

/** Dialog „Neue Kostenstelle“ bzw. „Kostenstelle bearbeiten“, in Übersicht und Detailseite derselbe. */
export function KostenstelleDialog({ dialog }: { dialog: KostenstelleDialogStand }) {
    const id = useId();
    const { entwurf, speichert } = dialog;
    const ohneName = !entwurf?.bezeichnung.trim();
    const absenden = (e: FormEvent) => {
        e.preventDefault();
        dialog.speichern();
    };

    return (
        <Dialog open={entwurf !== null} onOpenChange={offen => { if (!offen) dialog.schliessen(); }} aria-labelledby={`${id}-titel`}>
            <DialogContent>
                <DialogHeader>
                    <DialogTitle id={`${id}-titel`}>{entwurf?.id ? 'Kostenstelle bearbeiten' : 'Neue Kostenstelle'}</DialogTitle>
                </DialogHeader>
                {entwurf && (
                    <form onSubmit={absenden} className="flex flex-col gap-4">
                        <div>
                            <Label htmlFor={`${id}-bezeichnung`}>Bezeichnung *</Label>
                            <Input
                                id={`${id}-bezeichnung`}
                                value={entwurf.bezeichnung}
                                onChange={e => dialog.setze({ bezeichnung: e.target.value })}
                                placeholder="z. B. Fuhrpark"
                                required
                                autoFocus
                            />
                        </div>
                        <div>
                            <Label htmlFor={`${id}-art`}>Art *</Label>
                            <Select
                                id={`${id}-art`}
                                value={entwurf.typ}
                                onChange={wert => dialog.setze({ typ: wert as KostenstellenTyp })}
                                options={KOSTENSTELLEN_TYP_OPTIONS}
                                aria-describedby={`${id}-art-hinweis`}
                            />
                            <p id={`${id}-art-hinweis`} className="mt-1.5 text-xs text-slate-600">{ART_HINWEIS[entwurf.typ]}</p>
                        </div>
                        <div>
                            <Label htmlFor={`${id}-beschreibung`}>Beschreibung</Label>
                            <Input
                                id={`${id}-beschreibung`}
                                value={entwurf.beschreibung}
                                onChange={e => dialog.setze({ beschreibung: e.target.value })}
                            />
                        </div>
                        <DialogFooter>
                            <Button type="button" variant="outline" onClick={dialog.schliessen} disabled={speichert}>Abbrechen</Button>
                            <Button type="submit" disabled={speichert || ohneName} title={ohneName ? 'Bitte eine Bezeichnung eintragen.' : undefined}>
                                {speichert && <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />}
                                Speichern
                            </Button>
                        </DialogFooter>
                    </form>
                )}
            </DialogContent>
        </Dialog>
    );
}
