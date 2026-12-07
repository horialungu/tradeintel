package com.gti.assistant.chat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PiiMaskerTest {

    @Test
    void masksEmailsCardsAndPhones() {
        assertThat(PiiMasker.mask("mail a.b@example.com")).isEqualTo("mail [EMAIL]");
        assertThat(PiiMasker.mask("card 4111 1111 1111 1111 please")).isEqualTo("card [CARD] please");
        assertThat(PiiMasker.mask("call +40 721 123 456")).isEqualTo("call [PHONE]");
        assertThat(PiiMasker.mask("call 555-123-4567")).isEqualTo("call [PHONE]");
    }

    @Test
    void leavesDatesAndFiguresAlone() {
        String q = "How did copper change between 2022-01-01 and 2022-12-31?";
        assertThat(PiiMasker.mask(q)).isEqualTo(q);
        assertThat(PiiMasker.mask("range 2022-01-01 2022-12-31")).isEqualTo("range 2022-01-01 2022-12-31");
        assertThat(PiiMasker.mask("trade value 913800000 USD in 2021")).isEqualTo("trade value 913800000 USD in 2021");
        assertThat(PiiMasker.mask("HS 7403 and 2709")).isEqualTo("HS 7403 and 2709");
    }

    @Test
    void aLongDigitStringThatFailsTheLuhnCheckIsNotACard() {
        assertThat(PiiMasker.mask("order 1234 5678 9012 3456")).isEqualTo("order 1234 5678 9012 3456");
    }

    @Test
    void nullIsSafe() {
        assertThat(PiiMasker.mask(null)).isNull();
    }
}