package com.team10.tetris.server;

/** 화면에서 문구를 바꿔도 처리할 수 있는 서버 요청 오류 코드. */
final class RequestFailure extends IllegalStateException {
    final String code;
    RequestFailure(String code, String message) { super(message); this.code = code; }
}
