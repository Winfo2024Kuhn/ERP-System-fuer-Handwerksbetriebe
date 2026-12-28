package org.example.kalkulationsprogramm.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.config.NurAdminEndpunkte.endpunkte;
import static org.example.kalkulationsprogramm.config.NurAdminEndpunkte.freiOhneAdmin;

import java.util.List;

import org.example.kalkulationsprogramm.controller.LohnSammelController;
import org.example.kalkulationsprogramm.controller.LohnabrechnungController;
import org.example.kalkulationsprogramm.controller.MitarbeiterController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;

/**
 * Wächter: Mitarbeiter und Lohnabrechnungen ändern am PC nur Admins. Ohne Admin-Rolle frei sind nur die hier
 * genannten, lesenden Endpunkte; ein neuer ohne {@link NurAdminAmPc} lässt diesen Test scheitern.
 *
 * <p>Bewusst nicht dabei: {@code MitarbeiterAnmeldeCodeController}. Den eigenen Anmelde-Code darf jeder Mitarbeiter
 * selbst erneuern, einen fremden nur ein Admin; geprüft in {@code MitarbeiterAnmeldeCodeSecurityTest} und
 * {@code AnmeldeCodeZugriffTest}.</p>
 */
class NurAdminMitarbeiterAbdeckungTest {

    private static final List<Class<?>> CONTROLLER = List.of(MitarbeiterController.class,
            LohnabrechnungController.class, LohnSammelController.class);

    @AfterEach
    void abmelden() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Mitarbeiter: ohne Admin-Rolle nur ansehen")
    void mitarbeiterNurAnsehen() {
        assertThat(freiOhneAdmin(List.of(MitarbeiterController.class))).containsExactlyInAnyOrder(
                "MitarbeiterController.list", "MitarbeiterController.seite", "MitarbeiterController.get",
                "MitarbeiterController.listDokumente", "MitarbeiterController.listNotizen",
                "MitarbeiterController.listStundenloehne");
    }

    @Test
    @DisplayName("Lohnabrechnungen: ohne Admin-Rolle nur ansehen, die Sammel-PDF gar nicht")
    void lohnabrechnungenNurAnsehen() {
        assertThat(freiOhneAdmin(List.of(LohnabrechnungController.class, LohnSammelController.class)))
                .containsExactlyInAnyOrder("LohnabrechnungController.berechtigung", "LohnabrechnungController.fassungen",
                        "LohnabrechnungController.fassungHerunterladen", "LohnabrechnungController.getByMitarbeiter",
                        "LohnabrechnungController.suche", "LohnabrechnungController.getAvailableYears",
                        "LohnabrechnungController.getById", "LohnabrechnungController.downloadPdf");
    }

    /** {@link NurAdminAmPc} lässt das Handy durch; deshalb darf hier kein Pfad in der Handy-Liste stehen. */
    @Test
    @DisplayName("Mit dem Handy-Code ist keiner dieser Endpunkte erreichbar")
    void handyErreichtNichts() {
        for (HandlerMethod endpunkt : endpunkte(CONTROLLER)) {
            RequestMapping anKlasse = AnnotatedElementUtils.findMergedAnnotation(endpunkt.getBeanType(), RequestMapping.class);
            RequestMapping anMethode = endpunkt.getMethodAnnotation(RequestMapping.class);
            String[] pfade = anMethode.path().length == 0 ? new String[] { "" } : anMethode.path();
            for (String pfad : pfade) {
                String adresse = (anKlasse.path()[0] + pfad).replaceAll("\\{[^}]++}", "1");
                for (RequestMethod methode : anMethode.method()) {
                    assertThat(MobileApiPolicy.allows(methode.name(), adresse)).as(methode + " " + adresse).isFalse();
                }
            }
        }
    }
}
