package org.example.kalkulationsprogramm.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.controller.BelegAnhangController;
import org.example.kalkulationsprogramm.controller.BelegController;
import org.example.kalkulationsprogramm.controller.BelegListeController;
import org.example.kalkulationsprogramm.controller.FesteKostenController;
import org.example.kalkulationsprogramm.controller.KasseShortcutController;
import org.example.kalkulationsprogramm.controller.KasseUebersichtController;
import org.example.kalkulationsprogramm.controller.KassenbuchController;
import org.example.kalkulationsprogramm.controller.KassenbuchungController;
import org.example.kalkulationsprogramm.controller.KostenstelleController;
import org.example.kalkulationsprogramm.controller.KostenstellenAuswertungController;
import org.example.kalkulationsprogramm.controller.KundenzahlungController;
import org.example.kalkulationsprogramm.controller.OffenePostenController;
import org.example.kalkulationsprogramm.controller.SammelueberweisungController;
import org.example.kalkulationsprogramm.controller.RechnungsuebersichtController;
import org.example.kalkulationsprogramm.controller.SachkontoController;
import org.example.kalkulationsprogramm.controller.SteuerberaterExportController;
import org.example.kalkulationsprogramm.controller.ZahlungsartController;
import org.example.kalkulationsprogramm.controller.miete.KostenVerteilungController;
import org.example.kalkulationsprogramm.controller.miete.MietabrechnungController;
import org.example.kalkulationsprogramm.controller.miete.MietobjektController;
import org.example.kalkulationsprogramm.controller.miete.RaumVerbrauchController;
import org.junit.jupiter.api.Test;
import org.springframework.util.AntPathMatcher;

/**
 * Wächter gegen Lücken in der Finanzen-Sperre: Jeder Endpunkt der Finanzen-Controller muss von
 * {@link FinanzenZugriffInterceptor#GESPERRTE_PFADE} erfasst sein oder ausdrücklich in
 * {@code FREIE_PFADE} stehen. Kommt ein Endpunkt unter einem anderen Pfad dazu, schlägt dieser
 * Test an. Neue Finanzen-Controller hier in {@code FINANZEN_CONTROLLER} eintragen.
 *
 * <p>Der {@code ProjektController} gehört nicht dazu: Nur einzelne seiner Pfade sind Finanzen
 * (Offene Posten, Erfolgsanalyse), das prüft der Interceptor-Test.</p>
 */
class FinanzenSperreAbdeckungTest {

    private static final List<Class<?>> FINANZEN_CONTROLLER = List.of(
            OffenePostenController.class, SammelueberweisungController.class, RechnungsuebersichtController.class,
            BelegController.class, BelegListeController.class, BelegAnhangController.class,
            SachkontoController.class, ZahlungsartController.class,
            KasseShortcutController.class, KasseUebersichtController.class,
            KassenbuchController.class, KassenbuchungController.class,
            SteuerberaterExportController.class,
            MietobjektController.class, MietabrechnungController.class, KostenVerteilungController.class,
            RaumVerbrauchController.class,
            KostenstelleController.class, KostenstellenAuswertungController.class,
            FesteKostenController.class, KundenzahlungController.class);

    private final AntPathMatcher matcher = new AntPathMatcher();

    @Test
    void jederFinanzenEndpunktIstGesperrtOderAusdruecklichFrei() {
        List<String> ungeschuetzt = new ArrayList<>();
        for (Class<?> controller : FINANZEN_CONTROLLER) {
            for (String pfad : ControllerPfade.von(controller)) {
                String beispiel = ControllerPfade.beispiel(pfad);
                boolean gesperrt = FinanzenZugriffInterceptor.GESPERRTE_PFADE.stream()
                        .anyMatch(m -> matcher.match(m, beispiel));
                boolean frei = FinanzenZugriffInterceptor.FREIE_PFADE.stream()
                        .anyMatch(m -> matcher.match(m, beispiel));
                if (!gesperrt && !frei) {
                    ungeschuetzt.add(controller.getSimpleName() + " " + pfad);
                }
            }
        }
        assertThat(ungeschuetzt).as("Finanzen-Endpunkte ohne Sperre").isEmpty();
    }

    @Test
    void waechterFindetUeberhauptEndpunkte() {
        assertThat(ControllerPfade.von(FesteKostenController.class)).isNotEmpty()
                .allMatch(p -> p.startsWith("/api/feste-kosten"));
    }
}
