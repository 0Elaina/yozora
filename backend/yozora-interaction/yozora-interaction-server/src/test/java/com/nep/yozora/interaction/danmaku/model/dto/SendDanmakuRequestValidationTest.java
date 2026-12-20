package com.nep.yozora.interaction.danmaku.model.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.nep.yozora.interaction.danmaku.model.enums.DanmakuMode;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuStatus;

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
    void normalizesDefaultsAndAcceptsValidSendPayload() {
        SendDanmakuRequest request = new SendDanmakuRequest(0, null, null, "  前方高能！  ");
        assertThat(request.mode()).isEqualTo(DanmakuMode.SCROLL);
        assertThat(request.color()).isEqualTo("#FFFFFF");
        assertThat(request.content()).isEqualTo("前方高能！");
        assertThat(validator.validate(request)).isEmpty();

        SendDanmakuRequest colored = new SendDanmakuRequest(1500, DanmakuMode.TOP, "#a1B2c3", "2333");
        assertThat(colored.color()).isEqualTo("#A1B2C3");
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

    @Test
    void validatesModerationQueryAndStatusDtosAtEntryBoundary() {
        DanmakuPageQuery invalidQuery = new DanmakuPageQuery();
        invalidQuery.setStatus(DanmakuStatus.DELETED);
        invalidQuery.setCreatedFrom(OffsetDateTime.parse("2026-12-20T10:00:00Z"));
        invalidQuery.setCreatedTo(OffsetDateTime.parse("2026-12-20T09:00:00Z"));
        assertThat(validator.validate(invalidQuery))
                .extracting(ConstraintViolation::getMessage)
                .containsExactlyInAnyOrder("状态筛选仅支持 NORMAL 或 HIDDEN", "开始时间不能晚于结束时间");

        assertThat(validator.validate(new UpdateDanmakuStatusRequest(DanmakuStatus.DELETED)))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("目标状态仅支持 NORMAL 或 HIDDEN");
        assertThat(validator.validate(new BatchUpdateDanmakuStatusRequest(List.of(1L), DanmakuStatus.DELETED)))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("目标状态仅支持 NORMAL 或 HIDDEN");
        assertThat(validator.validate(new UpdateDanmakuStatusRequest(DanmakuStatus.HIDDEN))).isEmpty();
    }
}
