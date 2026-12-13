package org.example.kalkulationsprogramm.service.mail.liste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Email.UnifiedEmailDto;
import org.example.kalkulationsprogramm.service.EmailThreadService;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungQuelle;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungTestHilfe;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

/** „Vielleicht Spam“ in Liste und Detail: Flag und fester Grund-Text. */
class EmailListenDtoMapperSpamVerdachtTest {

    private final EmailListenDtoMapper mapper = new EmailListenDtoMapper(mock(EmailThreadService.class));

    @Test
    void ohneVerdachtKeinFlag() {
        Email email = new Email();
        EinordnungTestHilfe.setzeKategorie(email, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH,
                LocalDateTime.of(2026, 12, 13, 10, 0));
        UnifiedEmailDto dto = new UnifiedEmailDto();

        mapper.spamVerdacht(email, dto);

        assertThat(dto.isSpamVerdacht()).isFalse();
        assertThat(dto.getSpamVerdachtGrund()).isNull();
    }

    @Test
    void verdachtMitGrund() {
        Email email = new Email();
        email.setDirection(EmailDirection.IN);
        EinordnungTestHilfe.setzeVerdacht(email, "VERDACHT_ABSENDERNAME,PUNKTE_10");
        UnifiedEmailDto dto = new UnifiedEmailDto();

        mapper.spamVerdacht(email, dto);

        assertThat(dto.isSpamVerdacht()).isTrue();
        assertThat(dto.getSpamVerdachtGrund()).isEqualTo("Der Absendername passt nicht zur Adresse.");
    }

    @Test
    void zugeordneteMailOderAnfrageZeigtKeinenVerdacht() {
        // Automatische Zuordnungen (Projekt, Anfrage, Lieferant) löschen den Verdacht nicht selbst –
        // sie liegen nicht mehr im Posteingang, also gibt es auch keinen Warnhinweis.
        Email zugeordnet = EinordnungTestHilfe.setzeVerdacht(new Email(), "VERDACHT_UNKLAR,PUNKTE_55");
        zugeordnet.setDirection(EmailDirection.IN);
        zugeordnet.assignToProjekt(new Projekt());
        Email anfrage = EinordnungTestHilfe.setzeVerdacht(new Email(), "VERDACHT_UNKLAR,PUNKTE_55");
        anfrage.setDirection(EmailDirection.IN);
        anfrage.setPotentialInquiry(true);

        for (Email email : new Email[] { zugeordnet, anfrage }) {
            UnifiedEmailDto dto = new UnifiedEmailDto();
            mapper.spamVerdacht(email, dto);
            assertThat(dto.isSpamVerdacht()).isFalse();
            assertThat(dto.getSpamVerdachtGrund()).isNull();
        }
    }

    @Test
    void jsonHeisstSpamVerdacht() throws Exception {
        UnifiedEmailDto dto = new UnifiedEmailDto();
        dto.setSpamVerdacht(true);
        dto.setSpamVerdachtGrund("Die Prüfung war nicht eindeutig.");

        String json = JsonMapper.builder().build().writeValueAsString(dto);

        assertThat(json).contains("\"spamVerdacht\":true")
                .contains("\"spamVerdachtGrund\":\"Die Prüfung war nicht eindeutig.\"");
    }
}
