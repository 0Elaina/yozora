package com.nep.yozora.interaction.comment.model.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.nep.yozora.interaction.comment.model.enums.CommentStatus;
import com.nep.yozora.interaction.comment.model.enums.CommentTargetType;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

class CommentRequestValidationTest {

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
    void normalizesLineBreaksAndRejectsInvalidCreatePayload() {
        CreateCommentRequest valid = new CreateCommentRequest(CommentTargetType.ANIME, 10L, "  第一行\r\n第二行  ");
        assertThat(valid.content()).isEqualTo("第一行\n第二行");
        assertThat(validator.validate(valid)).isEmpty();

        CreateCommentRequest invalid = new CreateCommentRequest(CommentTargetType.EPISODE, 0L, "bad\u0000text");
        Set<ConstraintViolation<CreateCommentRequest>> violations = validator.validate(invalid);
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder("targetId", "content");

        CreateReplyRequest tooLong = new CreateReplyRequest("a".repeat(1001));
        assertThat(validator.validate(tooLong))
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactly("content");
    }

    @Test
    void validatesModerationQueryAndStatusDtosAtEntryBoundary() {
        CommentPageQuery invalidQuery = new CommentPageQuery();
        invalidQuery.setStatus(CommentStatus.DELETED);
        invalidQuery.setCreatedFrom(OffsetDateTime.parse("2026-12-20T10:00:00Z"));
        invalidQuery.setCreatedTo(OffsetDateTime.parse("2026-12-20T09:00:00Z"));
        assertThat(validator.validate(invalidQuery))
                .extracting(ConstraintViolation::getMessage)
                .containsExactlyInAnyOrder("状态筛选仅支持 NORMAL 或 BLOCKED", "开始时间不能晚于结束时间");

        assertThat(validator.validate(new UpdateCommentStatusRequest(CommentStatus.DELETED)))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("目标状态仅支持 NORMAL 或 BLOCKED");
        assertThat(validator.validate(new BatchUpdateCommentStatusRequest(List.of(1L), CommentStatus.DELETED)))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("目标状态仅支持 NORMAL 或 BLOCKED");
        assertThat(validator.validate(new UpdateCommentStatusRequest(CommentStatus.BLOCKED))).isEmpty();
    }
}
