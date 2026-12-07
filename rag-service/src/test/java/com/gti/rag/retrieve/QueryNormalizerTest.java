package com.gti.rag.retrieve;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import com.gti.rag.config.RagProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class QueryNormalizerTest {

    private static RagProperties props(Map<String, String> acronyms) {
        return new RagProperties(null, null, null, null, null, "x", "m", acronyms);
    }

    private final QueryNormalizer normalizer = new QueryNormalizer(props(Map.of("HS", "Harmonized System",
            "LME", "London Metal Exchange")));

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Please tell me the price of copper?|the price of copper",
            "can you list wheat exporters|list wheat exporters",
            "Could you explain tariffs???|explain tariffs",
            "kindly, show gold trends|show gold trends",
            "tell me about oil|about oil",
            "what drives copper prices|what drives copper prices",
            "  extra   spaces   here  |extra spaces here",
            "Would you summarise the report ?|summarise the report",
            "please please list soybean imports|list soybean imports",
            "I want to know about LNG|about LNG",
            "plain query|plain query",
            "Please, can you tell me how to handle trade?|how to handle trade",
            "questions? inside? stay|questions? inside? stay",
            "TELL ME copper outlook|copper outlook",
            "what is a pleasant market?|what is a pleasant market",
    })
    void cleansPoliteFillerAndQuestionMarks(String input, String expected) {
        assertThat(normalizer.clean(input)).isEqualTo(expected);
    }

    @Test
    void appendsTheFullFormAfterAnAcronym() {
        assertThat(normalizer.normalize("What is the HS code for gold?"))
            .isEqualTo("What is the HS (Harmonized System) code for gold");
    }

    @Test
    void doesNotExpandAcronymsInsideOtherWords() {
        assertThat(normalizer.expandAcronyms("this wishes phrase")).isEqualTo("this wishes phrase");
        assertThat(normalizer.expandAcronyms("HSBC and LMEX")).isEqualTo("HSBC and LMEX");
    }

    @Test
    void zeroMatchesPassesTheQueryThrough() {
        assertThat(normalizer.expandAcronyms("copper supply")).isEqualTo("copper supply");
    }

    @Test
    void isIdempotent() {
        String once = normalizer.normalize("Please explain HS and LME rules?");
        assertThat(normalizer.normalize(once)).isEqualTo(once);
    }

    @Test
    void worksWithoutAnyConfiguredAcronyms() {
        assertThat(new QueryNormalizer(props(null)).normalize("HS code?")).isEqualTo("HS code");
    }

    @Test
    @Timeout(2)
    void adversarialInputFinishesQuickly() {
        String evil = "please ".repeat(5000) + "?".repeat(5000) + " ".repeat(5000);
        assertThat(normalizer.normalize(evil)).isNotNull();
    }
}
