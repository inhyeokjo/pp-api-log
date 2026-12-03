package com.example.consumer;

import java.io.IOException;
import java.util.Map;

import org.slf4j.MDC;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.filter.OncePerRequestFilter;

import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogLevel;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 라이브러리를 의존성으로 추가한 "사용하는 쪽" 애플리케이션을 흉내 낸 테스트용 앱.
 * 라이브러리와 다른 패키지에 두어 컴포넌트 스캔 없이 자동 설정만으로 동작하는지 검증한다.
 */
@SpringBootApplication
public class ConsumerApplication {

	public static void main(String[] args) {
		SpringApplication.run(ConsumerApplication.class, args);
	}

	/** 사용하는 쪽에서 requestId를 MDC에 넣는 필터 (라이브러리 필터보다 먼저 실행) */
	@Bean
	FilterRegistrationBean<OncePerRequestFilter> mdcFilter() {
		FilterRegistrationBean<OncePerRequestFilter> registration = new FilterRegistrationBean<>(new OncePerRequestFilter() {
			@Override
			protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
				throws ServletException, IOException {
				String requestId = request.getHeader("X-Request-Id");
				if (requestId != null) {
					MDC.put("requestId", requestId);
				}
				try {
					filterChain.doFilter(request, response);
				} finally {
					MDC.clear();
				}
			}
		});
		registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
		return registration;
	}

	@RestController
	static class SampleController {

		private final MemoRepository memoRepository;

		SampleController(MemoRepository memoRepository) {
			this.memoRepository = memoRepository;
		}

		@GetMapping("/api/ok")
		Map<String, String> ok() {
			return Map.of("message", "ok");
		}

		@PostMapping("/api/echo")
		Map<String, Object> echo(@RequestBody Map<String, Object> body) {
			return body;
		}

		@PostMapping("/api/fail")
		Map<String, Object> fail(@RequestBody Map<String, Object> body) {
			throw new IllegalArgumentException("invalid input: " + body.get("name"));
		}

		@GetMapping("/api/bad-request")
		ResponseEntity<Map<String, String>> badRequestWithoutException() {
			return ResponseEntity.badRequest().body(Map.of("error", "no exception"));
		}

		@PostMapping("/api/raw")
		ResponseEntity<String> raw(@RequestBody(required = false) byte[] body) {
			return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("rejected " + (body == null ? 0 : body.length) + " bytes");
		}

		@ApiAccessLogging(successLogLevel = ApiAccessLogLevel.NONE, failLogLevel = ApiAccessLogLevel.NONE)
		@GetMapping("/api/silent")
		Map<String, String> silent() {
			return Map.of("message", "silent");
		}

		@ApiAccessLogging(successLogLevel = ApiAccessLogLevel.DETAIL)
		@PostMapping("/api/detail")
		Map<String, Object> detail(@RequestBody Map<String, Object> body) {
			return Map.of("received", body);
		}

		@GetMapping("/api/ignored")
		Map<String, String> ignored() {
			return Map.of("message", "ignored");
		}

		@PostMapping("/api/memos")
		Memo createMemo(@RequestBody Map<String, String> body) {
			return memoRepository.save(new Memo(body.get("content")));
		}
	}

	@RestControllerAdvice
	static class GlobalExceptionHandler {
		@ExceptionHandler(IllegalArgumentException.class)
		ResponseEntity<Map<String, String>> handle(IllegalArgumentException exception) {
			return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
		}
	}
}
