package com.jiphyeonjeon.choseongschool.common.network;

/** TCP 연결과 한 줄 메시지에 적용하는 공통 설정. */
public final class NetworkConstants {
    public static final int DEFAULT_PORT = 50024;
    public static final int CONNECT_TIMEOUT_MS = 3000;
    public static final int MAX_LINE_LENGTH = 4096;

    private NetworkConstants() { }
}
