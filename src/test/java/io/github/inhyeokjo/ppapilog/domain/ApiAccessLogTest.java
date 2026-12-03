package io.github.inhyeokjo.ppapilog.domain;

import static org.assertj.core.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.StreamUtils;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

class ApiAccessLogTest {

	private ContentCachingRequestWrapper request;
	private ContentCachingResponseWrapper response;
	private LocalDateTime requestTime;

	@BeforeEach
	void setUp() throws IOException {
		MockHttpServletRequest rawRequest = new MockHttpServletRequest("POST", "/api/orders");
		rawRequest.setContentType("application/json");
		rawRequest.setContent("{\"item\":\"book\"}".getBytes(StandardCharsets.UTF_8));
		rawRequest.addHeader("User-Agent", "JUnit");
		rawRequest.addHeader("x-forwarded-for", "203.0.113.10");
		request = new ContentCachingRequestWrapper(rawRequest);
		StreamUtils.copyToByteArray(request.getInputStream());

		response = new ContentCachingResponseWrapper(new MockHttpServletResponse());
		response.setStatus(201);
		response.setContentType("application/json");
		response.getOutputStream().write("{\"id\":1}".getBytes(StandardCharsets.UTF_8));

		requestTime = LocalDateTime.now().minusNanos(5_000_000);
		MDC.put("requestId", "req-123");
	}

	@AfterEach
	void tearDown() {
		MDC.clear();
		LogContext.clear();
	}

	private static Object field(ApiAccessLog log, String name) {
		return ReflectionTestUtils.getField(log, name);
	}

	@Test
	@DisplayName("SHORT 로그는 요청 메타데이터만 남기고 헤더/바디/스택트레이스는 남기지 않는다")
	void shortLog() {
		ApiAccessLog log = ApiAccessLog.makeShortApiAccessLog(request, response, requestTime);

		assertThat(field(log, "id")).isNull();
		assertThat(field(log, "requestId")).isEqualTo("req-123");
		assertThat(field(log, "requestTime")).isEqualTo(requestTime);
		assertThat((LocalDateTime) field(log, "responseTime")).isAfterOrEqualTo(requestTime);
		assertThat((Long) field(log, "executionTime")).isGreaterThanOrEqualTo(0L);
		assertThat(field(log, "method")).isEqualTo("POST");
		assertThat(field(log, "uri")).isEqualTo("/api/orders");
		assertThat(field(log, "responseCode")).isEqualTo("201");
		assertThat(field(log, "clientIp")).isEqualTo("203.0.113.10");
		assertThat(field(log, "userAgent")).isEqualTo("JUnit");

		assertThat(field(log, "stackTrace")).isNull();
		assertThat(field(log, "requestHeader")).isNull();
		assertThat(field(log, "requestBody")).isNull();
		assertThat(field(log, "responseHeader")).isNull();
		assertThat(field(log, "responseBody")).isNull();
	}

	@Test
	@DisplayName("DETAIL 로그는 헤더, 바디, 스택트레이스까지 남긴다")
	void detailLog() {
		LogContext.setException(new IllegalStateException("detail-boom"));

		ApiAccessLog log = ApiAccessLog.makeDetailApiAccessLog(request, response, requestTime, true);

		assertThat(field(log, "requestId")).isEqualTo("req-123");
		assertThat(field(log, "method")).isEqualTo("POST");
		assertThat(field(log, "uri")).isEqualTo("/api/orders");
		assertThat(field(log, "responseCode")).isEqualTo("201");
		assertThat((String) field(log, "requestHeader")).contains("User-Agent : JUnit");
		assertThat(field(log, "requestBody")).isEqualTo("{\"item\":\"book\"}");
		assertThat((String) field(log, "responseHeader")).contains("Content-Type : application/json");
		assertThat(field(log, "responseBody")).isEqualTo("{\"id\":1}");
		assertThat((String) field(log, "stackTrace")).contains("IllegalStateException: detail-boom");
	}

	@Test
	@DisplayName("DETAIL 로그에서 REST가 아니면 응답 바디(뷰 HTML)를 남기지 않는다")
	void detailLogNonRest() {
		ApiAccessLog log = ApiAccessLog.makeDetailApiAccessLog(request, response, requestTime, false);

		assertThat(field(log, "responseBody")).isEqualTo("");
		assertThat(field(log, "requestBody")).isEqualTo("{\"item\":\"book\"}");
	}

	@Test
	@DisplayName("예외가 없으면 DETAIL 로그의 스택트레이스는 빈 문자열이다")
	void detailLogWithoutException() {
		ApiAccessLog log = ApiAccessLog.makeDetailApiAccessLog(request, response, requestTime, true);

		assertThat(field(log, "stackTrace")).isEqualTo("");
	}

	@Test
	@DisplayName("MDC에 requestId가 없으면 null로 남긴다")
	void noRequestId() {
		MDC.clear();

		ApiAccessLog log = ApiAccessLog.makeShortApiAccessLog(request, response, requestTime);

		assertThat(field(log, "requestId")).isNull();
	}

	@Test
	@DisplayName("빈 로그는 모든 필드가 비어 있다")
	void emptyLog() {
		ApiAccessLog log = ApiAccessLog.emptyApiAccessLog();

		assertThat(field(log, "id")).isNull();
		assertThat(field(log, "uri")).isNull();
		assertThat(field(log, "requestTime")).isNull();
	}
}
