import { Button } from '../../../components/ui/button';
import { Input } from '../../../components/ui/input';
import { Select } from '../../../components/ui/select-custom';
import type { BestellungEmailFormular } from './useBestellungEmailFormular';

/** Empfänger, CC, Von und Betreff des Bestell-Dialogs. */
export function BestellungEmailFelder({ formular }: { formular: BestellungEmailFormular }) {
    const f = formular;
    return (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {/* Empfänger */}
            <div>
                <label className="block text-sm font-medium text-slate-700 mb-1">Empfänger *</label>
                {!f.showCustomRecipient ? (
                    <div className="space-y-2">
                        <Select
                            value={f.recipient}
                            onChange={(value) => {
                                if (value === '__custom__') {
                                    f.setShowCustomRecipient(true);
                                } else {
                                    f.setRecipient(value);
                                }
                            }}
                            options={[
                                ...f.lieferantenEmails.map(email => ({ value: email, label: email })),
                                { value: '__custom__', label: 'Andere E-Mail eingeben...' }
                            ]}
                            placeholder="Empfänger wählen"
                        />
                    </div>
                ) : (
                    <div className="flex gap-2">
                        <Input
                            value={f.customRecipient}
                            onChange={e => f.setCustomRecipient(e.target.value)}
                            placeholder="E-Mail-Adresse eingeben"
                            className="flex-1"
                        />
                        <Button variant="outline" size="sm" onClick={() => f.setShowCustomRecipient(false)}>
                            Zurück
                        </Button>
                    </div>
                )}
            </div>

            {/* CC */}
            <div>
                <label className="block text-sm font-medium text-slate-700 mb-1">CC</label>
                <Select
                    value={f.cc}
                    onChange={(value) => f.setCc(value)}
                    options={[
                        { value: '', label: 'Keine' },
                        ...f.lieferantenEmails.map(email => ({ value: email, label: email })),
                        { value: 'manual', label: 'Manuell eingeben' }
                    ]}
                    placeholder="CC wählen"
                />
                {f.cc === 'manual' && (
                    <Input
                        value={f.ccManual}
                        onChange={e => f.setCcManual(e.target.value)}
                        placeholder="CC E-Mail-Adresse"
                        className="mt-2"
                    />
                )}
            </div>

            {/* Von */}
            <div>
                <label className="block text-sm font-medium text-slate-700 mb-1">Von</label>
                <Select
                    value={f.fromAddress}
                    onChange={(value) => f.setFromAddress(value)}
                    options={f.fromAddresses.map(addr => ({ value: addr, label: addr }))}
                    placeholder="Absender wählen"
                />
            </div>

            {/* Betreff */}
            <div>
                <label className="block text-sm font-medium text-slate-700 mb-1">Betreff</label>
                <Input
                    value={f.subject}
                    onChange={e => f.setSubject(e.target.value)}
                    placeholder="Betreff"
                />
            </div>
        </div>
    );
}
