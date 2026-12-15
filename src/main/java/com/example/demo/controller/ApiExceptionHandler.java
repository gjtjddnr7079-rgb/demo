package com.example.demo.controller;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice // [7주차 연습 ②] API 컨트롤러에서 발생하는 예외를 한 곳에서 처리
public class ApiExceptionHandler {

    // [7주차 연습 ②] 잘못된 입력, 중복 아이디, 본인 권한 변경·삭제 시도 등 -> 400 Bad Request
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity handleIllegalArgument(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }

    // [13주차 단계 1] 정원 마감, 이미 신청한 모집글, 일반 글 신청 등 -> 409 Conflict
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity conflict(IllegalStateException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
    }
}