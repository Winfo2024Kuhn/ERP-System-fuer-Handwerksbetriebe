import { Home, Phone, User } from 'lucide-react';
import { DatePicker } from '../../components/ui/datepicker';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import type { MitarbeiterEntwurf } from './mitarbeiterEntwurf';

type TextFeld = 'vorname' | 'nachname' | 'email' | 'telefon' | 'festnetz' | 'strasse' | 'plz' | 'ort';

interface Props {
    formular: MitarbeiterEntwurf;
    onChange: (teil: MitarbeiterEntwurf) => void;
}

/** Linke Spalte des Bearbeiten-Dialogs: Name, Geburtstag, Kontakt, Adresse. */
export function PersoenlicheDatenFelder({ formular, onChange }: Props) {
    const feld = (name: TextFeld, beschriftung: string, extra: { type?: string; placeholder?: string } = {}) => (
        <>
            <Label htmlFor={name} className="text-xs">{beschriftung}</Label>
            <Input
                id={name}
                type={extra.type}
                value={formular[name] || ''}
                onChange={e => onChange({ [name]: e.target.value })}
                placeholder={extra.placeholder}
            />
        </>
    );

    return (
        <div className="space-y-6">
            {/* Name */}
            <div className="space-y-3">
                <h3 className="text-sm font-semibold text-slate-500 uppercase tracking-wide flex items-center gap-2">
                    <User className="w-4 h-4" /> Persönliche Daten
                </h3>
                <div className="grid grid-cols-2 gap-3">
                    <div className="space-y-1">{feld('vorname', 'Vorname')}</div>
                    <div className="space-y-1">{feld('nachname', 'Nachname')}</div>
                </div>
                <div className="space-y-1">
                    <Label htmlFor="geburtstag" className="text-xs">Geburtstag</Label>
                    <DatePicker
                        value={formular.geburtstag || ''}
                        onChange={value => onChange({ geburtstag: value })}
                        placeholder="Geburtstag wählen"
                    />
                </div>
            </div>

            {/* Kontakt */}
            <div className="space-y-3">
                <h3 className="text-sm font-semibold text-slate-500 uppercase tracking-wide flex items-center gap-2">
                    <Phone className="w-4 h-4" /> Kontakt
                </h3>
                <div className="space-y-1">{feld('email', 'E-Mail', { type: 'email', placeholder: 'max.mustermann@firma.de' })}</div>
                <div className="grid grid-cols-2 gap-3">
                    <div className="space-y-1">{feld('telefon', 'Mobil', { type: 'tel', placeholder: '+49 170 123456' })}</div>
                    <div className="space-y-1">{feld('festnetz', 'Festnetz', { type: 'tel', placeholder: '+49 9721 12345' })}</div>
                </div>
            </div>

            {/* Adresse */}
            <div className="space-y-3">
                <h3 className="text-sm font-semibold text-slate-500 uppercase tracking-wide flex items-center gap-2">
                    <Home className="w-4 h-4" /> Adresse
                </h3>
                <div className="space-y-1">{feld('strasse', 'Straße & Hausnummer', { placeholder: 'Musterstraße 1' })}</div>
                <div className="grid grid-cols-3 gap-3">
                    <div className="space-y-1">{feld('plz', 'PLZ', { placeholder: '97421' })}</div>
                    <div className="space-y-1 col-span-2">{feld('ort', 'Ort', { placeholder: 'Schweinfurt' })}</div>
                </div>
            </div>
        </div>
    );
}
