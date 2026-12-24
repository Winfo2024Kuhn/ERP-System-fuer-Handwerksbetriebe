import { Outlet, useLocation } from 'react-router-dom';
import { RibbonNavigation } from './RibbonNav';
import { MobileBottomNav } from './MobileBottomNav';
import { KiHilfeChat } from '../KiHilfeChat';
import { AnrufFensterHost } from '../../features/telefon/AnrufFensterHost';
import { useBerechtigungenJeBenutzer } from '../../hooks/useBerechtigungenJeBenutzer';
import { ZeiterfassungSchutz } from '../../features/zeiterfassung/ZeiterfassungSchutz';
import { FinanzenSchutz } from '../../features/finanzen/FinanzenSchutz';
import { useKiFunktionAktiv } from '../../features/ki/useKiAktiv';

export function MainLayout() {
  const { pathname } = useLocation();
  useBerechtigungenJeBenutzer();
  const kiHilfeAktiv = useKiFunktionAktiv('PROGRAMM_HILFE');
  const isEmailCenter = pathname === '/emails' || pathname.startsWith('/emails/');
  return (
    <div className="h-dvh bg-slate-50 flex flex-col overflow-hidden">
      {/* Desktop Navigation - hidden on mobile */}
      <div className="hidden md:block">
        <RibbonNavigation />
      </div>

      {/*
        overflow-x-auto statt overflow-x-hidden: ein Ueberstand wird ab jetzt
        sichtbar (Scrollbalken) statt still abgeschnitten. Der Scrollbalken
        selbst ist nur ein Sicherheitsnetz fuer kuenftige Regressionen -- nach
        den Rahmen-/Raster-Fixes (siehe DetailLayout.tsx) soll hier im
        Normalfall gar kein Ueberstand mehr entstehen, und genau das prueft
        die Design-Pruefung (keinHorizontalerUeberlauf misst main, siehe
        e2e/hilfen/design.ts).
      */}
      <main className={isEmailCenter
        ? "flex-1 min-h-0 w-full overflow-hidden relative"
        : "flex-1 w-full px-4 md:px-8 pt-4 md:pt-8 pb-20 md:pb-8 [--main-unten:5rem] md:[--main-unten:2rem] overflow-y-auto overflow-x-auto relative"}>
        <ZeiterfassungSchutz>
          <FinanzenSchutz>
            <Outlet />
          </FinanzenSchutz>
        </ZeiterfassungSchutz>
      </main>

      {/* Mobile Bottom Navigation */}
      <MobileBottomNav />

      {/*
        Global KI-Hilfe Chat. Ohne KI-Schlüssel gar nicht einhängen: Der Chat
        stellt seinen Offen-Zustand aus dem localStorage wieder her und ginge
        sonst von selbst auf, obwohl niemand eine Antwort bekäme.
      */}
      {kiHilfeAktiv && <KiHilfeChat />}

      {/* Großes Anruf-Fenster bei eingehenden Anrufen (nur mit Telefon-Recht) */}
      <AnrufFensterHost />
    </div>
  );
}
