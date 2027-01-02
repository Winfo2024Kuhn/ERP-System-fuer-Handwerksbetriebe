import { CircleCheck } from 'lucide-react';
import { cn } from '../../lib/utils';

/** Was mit dem vorigen Beleg passiert ist. Steht im Kopf statt als Einblendung, die sonst den nächsten verdeckt. */
export function VorigerStand({ text }: { text: string }) {
    return (
        <p role="status" className={cn('min-w-0 items-center gap-2 text-sm text-emerald-800', text ? 'flex max-sm:w-full' : 'sr-only')}>
            {text && <CircleCheck className="h-4 w-4 shrink-0" aria-hidden="true" />}{text}
        </p>
    );
}
