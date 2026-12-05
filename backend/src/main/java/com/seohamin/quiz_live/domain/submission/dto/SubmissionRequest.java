package com.seohamin.quiz_live.domain.submission.dto;

import com.seohamin.quiz_live.domain.question.entity.Language;

/**
 * S1 답안 제출 (JSON): 객관식은 choiceIndex, 코드는 language · sourceCode
 * 그림은 multipart(image)로 보낸다
 */
public record SubmissionRequest(
        Integer choiceIndex,
        Language language,
        String sourceCode
) {
}
