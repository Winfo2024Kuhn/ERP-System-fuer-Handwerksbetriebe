import { Plus } from 'lucide-react';
import { Button } from '../../components/ui/button';

export function MaterialKnopf({ onClick, variant, className }: { onClick: () => void; variant: 'ghost' | 'outline'; className?: string }) {
    return (
        <Button type="button" variant={variant} size="sm" onClick={onClick} className={className}>
            <Plus className="h-4 w-4" aria-hidden="true" />
            Material hinzufügen
        </Button>
    );
}
