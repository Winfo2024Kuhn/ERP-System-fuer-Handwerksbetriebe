import type { ComponentProps } from 'react';
import { Button } from '../../components/ui/button';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { ArbeitsdatenFelder } from './ArbeitsdatenFelder';
import { PersoenlicheDatenFelder } from './PersoenlicheDatenFelder';

type Props = ComponentProps<typeof ArbeitsdatenFelder> & {
    offen: boolean;
    onOffen: (offen: boolean) => void;
    onSpeichern: () => void;
};

/** Dialog „Neuer Mitarbeiter“ bzw. „Mitarbeiter bearbeiten“ mit beiden Formularspalten; öffnet nur für Admins. */
export function MitarbeiterBearbeitenDialog({ offen, onOffen, onSpeichern, ...felder }: Props) {
    return (
        <Dialog open={offen} onOpenChange={onOffen}>
            <DialogContent className="max-w-4xl max-h-[90vh] overflow-y-auto">
                <DialogHeader>
                    <DialogTitle className="text-xl">{felder.formular.id ? 'Mitarbeiter bearbeiten' : 'Neuer Mitarbeiter'}</DialogTitle>
                </DialogHeader>

                <div className="grid grid-cols-1 lg:grid-cols-2 gap-6 py-4">
                    <PersoenlicheDatenFelder formular={felder.formular} onChange={felder.onChange} />
                    <ArbeitsdatenFelder {...felder} />
                </div>

                <DialogFooter className="border-t pt-4">
                    <Button variant="outline" onClick={() => onOffen(false)}>Abbrechen</Button>
                    <Button onClick={onSpeichern} className="bg-rose-600 text-white hover:bg-rose-700">Speichern</Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
