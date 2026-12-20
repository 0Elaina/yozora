package com.nep.yozora.interaction.danmaku.model.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.nep.yozora.interaction.danmaku.model.enums.DanmakuMode;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

class SendDanmakuRequestValidationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    void acceptsValidPayloadWithOptionalDefaults() {
        SendDanmakuRequest request = new SendDanmakuRequest(0, null, null, "前方高能！");
        assertThat(validator.validate(request)).isEmpty();

        SendDanmakuRequest colored = new SendDanmakuRequest(1500, DanmakuMode.TOP, "#a1B2c3", "2333");
        assertThat(validator.validate(colored)).isEmpty();
    }

    @Test
    void rejectsInvalidColorControlCharsAndOversizedContent() {
        SendDanmakuRequest invalid = new SendDanmakuRequest(-1, DanmakuMode.BOTTOM, "red", "line1\nline2");
        Set<ConstraintViolation<SendDanmakuRequest>> violations = validator.validate(invalid);
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder("timeMs", "color", "content");

        SendDanmakuRequest tooLong = new SendDanmakuRequest(100, DanmakuMode.SCROLL, "#FFFFFF", "a".repeat(101));
        assertThat(validator.validate(tooLong))
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactly("content");
    }
}
