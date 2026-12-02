package com.jiphyeonjeon.choseongschool.common.network;

import com.jiphyeonjeon.choseongschool.common.GameConstants.Protocol;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.Objects;
import java.util.regex.Pattern;

/** 메시지 한 줄의 길이 제한 및 줄바꿈 검증 */
public final class LineMessages {
    private static final Pattern FIELD_SEPARATOR = Pattern.compile(Pattern.quote(Protocol.SEPARATOR));

    private LineMessages() { }

    public static String[] split(String line) {
        return FIELD_SEPARATOR.split(line, -1); // HINT|처럼 마지막 필드가 비어 있어도 보존한다.
    }

    /** split의 반대. 이름|값|값... 한 줄로 만든다 */
    public static String join(String type, Object... fields) {
        StringBuilder line = new StringBuilder(type);
        for (Object field : fields) {
            line.append(Protocol.SEPARATOR).append(field);
        }
        return line.toString();
    }

    public static void validate(String line) {
        Objects.requireNonNull(line);
        if (line.length() > NetworkConstants.MAX_LINE_LENGTH || line.indexOf('\n') >= 0 || line.indexOf('\r') >= 0) {
            throw new IllegalArgumentException("메시지 길이나 줄바꿈을 확인해 주세요.");
        }
    }

    public static String read(BufferedReader input) throws IOException {
        StringBuilder line = new StringBuilder();
        int ch;
        while ((ch = input.read()) != -1) {
            if (ch == '\n') {
                if (!line.isEmpty() && line.charAt(line.length() - 1) == '\r') line.setLength(line.length() - 1);
                return line.toString();
            }
            if (line.length() >= NetworkConstants.MAX_LINE_LENGTH) throw new IOException("메시지가 너무 깁니다.");
            line.append((char) ch);
        }
        return line.isEmpty() ? null : line.toString();
    }
}
