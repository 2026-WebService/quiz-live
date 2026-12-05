package com.seohamin.quiz_live.domain.judge.service;

/**
 * 출력 비교: 줄 끝 공백과 끝의 빈 줄(마지막 줄바꿈)은 무시한다 (노션 명세 Q1)
 * 줄바꿈은 \n과 \r\n을 같게 본다
 */
final class OutputComparator {

    private OutputComparator() {
    }

    static boolean matches(final String actual, final String expected) {
        return normalize(actual).equals(normalize(expected));
    }

    static String normalize(final String text) {
        final String[] lines = text.replace("\r\n", "\n").split("\n", -1);
        int end = lines.length;
        while (end > 0 && lines[end - 1].stripTrailing().isEmpty()) {
            end--;
        }
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < end; i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(lines[i].stripTrailing());
        }
        return sb.toString();
    }
}
