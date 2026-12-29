package eu.simpl.vocabulary;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class VocabularyManagerApplicationTest {

    @Test
    void contextLoads() {
        // the whole application context starts without a store or an identity provider
    }

    @Test
    void isAnnotatedAsTheApplication() {
        assertThat(VocabularyManagerApplication.class.isAnnotationPresent(SpringBootApplication.class)).isTrue();
        assertThat(VocabularyManagerApplication.class.isAnnotationPresent(ConfigurationPropertiesScan.class))
                .isTrue();
    }

}
