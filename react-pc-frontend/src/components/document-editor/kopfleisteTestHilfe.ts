import { screen, within } from '@testing-library/react';
import type { UserEvent } from '@testing-library/user-event';

/** Die drei Menüs der Editor-Kopfleiste. */
export type KopfMenue = 'Einfügen' | 'Weitere Aktionen' | 'Versenden';

/**
 * Nur für Tests: öffnet ein Menü der Kopfleiste und wählt einen Eintrag –
 * z. B. `kopfAktion(user, 'Versenden', /PDF herunterladen/)`.
 */
export async function kopfAktion(user: UserEvent, menue: KopfMenue, eintrag: string | RegExp): Promise<void> {
    await user.click(screen.getByRole('button', { name: menue }));
    const liste = await screen.findByRole('menu');
    await user.click(within(liste).getByRole('menuitem', { name: eintrag }));
}
