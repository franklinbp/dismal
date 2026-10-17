package com.dismal.distribuciones.modules.security.util;

import com.dismal.distribuciones.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class PhoneNormalizerTest {
    @Test
    void normalizesEcuadorLocalAndInternationalNumbers() {
        assertThat(PhoneNormalizer.normalize("0991234567")).isEqualTo("+593991234567");
        assertThat(PhoneNormalizer.normalize("+593 99 123 4567")).isEqualTo("+593991234567");
        assertThat(PhoneNormalizer.normalize("00593991234567")).isEqualTo("+593991234567");
    }

    @Test
    void rejectsForeignAndInvalidNumbers() {
        assertThatThrownBy(() -> PhoneNormalizer.normalize("+51987654321"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> PhoneNormalizer.normalize("123"))
                .isInstanceOf(BadRequestException.class);
    }
}
