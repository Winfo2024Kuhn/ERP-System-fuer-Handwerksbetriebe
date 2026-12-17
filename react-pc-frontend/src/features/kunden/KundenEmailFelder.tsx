import React from 'react';
import { Plus } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import type { EmailZeile } from './useKundenEmailZeilen';

interface KundenEmailFelderProps {
    zeilen: EmailZeile[];
    max: number;
    onAendern: (index: number, wert: string) => void;
    onHinzufuegen: () => void;
    onEntfernen: (index: number) => void;
}

/** Bis zu `max` E-Mail-Adressen des Kunden; die erste ist die Haupt-Adresse. */
export const KundenEmailFelder: React.FC<KundenEmailFelderProps> = ({ zeilen, max, onAendern, onHinzufuegen, onEntfernen }) => (
    <div>
        <div className="flex items-center justify-between mb-2">
            <Label>E-Mail-Adressen</Label>
            <Button variant="outline" size="sm" onClick={onHinzufuegen} disabled={zeilen.length >= max}>
                <Plus className="w-4 h-4" /> Hinzufügen
            </Button>
        </div>
        <div className="space-y-2">
            {zeilen.map((zeile, index) => (
                <div key={zeile.id} className="flex gap-2">
                    <Input type="email" value={zeile.wert} onChange={e => onAendern(index, e.target.value)} placeholder="beispiel@firma.de" className="flex-1" />
                    <Button variant="outline" size="sm" onClick={() => onEntfernen(index)}>Entfernen</Button>
                </div>
            ))}
        </div>
    </div>
);
