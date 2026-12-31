import { useState } from 'react';
import { FileText } from 'lucide-react';
import { SteuerberaterPaketDialog, type SteuerberaterPaketAnhang } from '../../components/kasse/SteuerberaterPaketDialog';
import { SteuerberaterBelegExportModal } from '../../components/SteuerberaterBelegExportModal';
import { Button } from '../../components/ui/button';

/** „Für den Steuerberater“: Paket zusammenstellen, danach herunterladen oder als E-Mail schicken. */
export function SteuerberaterKnopf({ className }: { className?: string }) {
    const [paketOffen, setPaketOffen] = useState(false);
    const [emailOffen, setEmailOffen] = useState(false);
    const [anhang, setAnhang] = useState<SteuerberaterPaketAnhang | null>(null);
    return (
        <>
            <Button type="button" variant="outline" className={className} title="Kassenunterlagen für den Steuerberater zusammenstellen" onClick={() => setPaketOffen(true)}>
                <FileText className="h-4 w-4" aria-hidden="true" />Für den Steuerberater
            </Button>
            <SteuerberaterBelegExportModal isOpen={emailOffen} anhang={anhang} onClose={() => { setEmailOffen(false); setAnhang(null); }} />
            <SteuerberaterPaketDialog offen={paketOffen} onClose={() => setPaketOffen(false)} onEmailPaket={(neu) => { setAnhang(neu); setEmailOffen(true); }} />
        </>
    );
}
