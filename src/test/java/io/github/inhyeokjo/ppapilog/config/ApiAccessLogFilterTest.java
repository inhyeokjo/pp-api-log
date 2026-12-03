package io.github.inhyeokjo.ppapilog.config;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import io.github.inhyeokjo.ppapilog.application.ApiAccessLogService;
import io.github.inhyeokjo.ppapilog.application.ApiAccessLogServiceFactory;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogLevel;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogging;
import io.github.inhyeokjo.ppapilog.domain.LogContext;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;

class ApiAccessLogFilterTest {

	@RestController
	static class SampleController {
		public String plain() {
			return "plain";
		}

		@ApiAccessLogging(successLogLevel = ApiAccessLogLevel.NONE, failLogLevel = ApiAccessLogLevel.NONE)
		public String silent() {
			return "silent";
		}

		@ApiAccessLogging(successLogLevel = ApiAccessLogLevel.SHORT, failLogLevel = ApiAccessLogLevel.SHORT)
		public String shortOnly() {
			return "short";
		}
	}

	private RequestMappingHandlerMapping handlerMapping;
	private ApiAccessLogServiceFactory factory;
	private ApiAccessLogService service;
	private ApiAccessLogFilter filter;

	private MockHttpServletRequest request;
	private MockHttpServletResponse response;

	@BeforeEach
	void setUp() {
		handlerMapping = mock(RequestMappingHandlerMapping.class);
		factory = mock(ApiAccessLogServiceFactory.class);
		service = mock(ApiAccessLogService.class);
		when(factory.of(any())).thenReturn(service);
		filter = new ApiAccessLogFilter(handlerMapping, factory, List.of("/css", "/images", "/favicon.ico"));

		request = new MockHttpServletRequest("POST", "/api/test");
		request.setContentType("application/json");
		request.setContent("{\"a\":1}".getBytes(StandardCharsets.UTF_8));
		response = new MockHttpServletResponse();
	}

	@AfterEach
	void tearDown() {
		LogContext.clear();
	}

	private void givenHandler(String methodName) throws Exception {
		SampleController controller = new SampleController();
		HandlerMethod handlerMethod = new HandlerMethod(controller, SampleController.class.getMethod(methodName));
		when(handlerMapping.getHandler(any())).thenReturn(new HandlerExecutionChain(handlerMethod));
	}

	/** 컨트롤러처럼 요청 바디를 읽고 응답을 쓰는 FilterChain */
	private static FilterChain chainWriting(int status, String body, AtomicReference<ServletRequest> seenRequest,
		AtomicReference<ServletResponse> seenResponse) {
		return (req, res) -> {
			seenRequest.set(req);
			seenResponse.set(res);
			req.getInputStream().readAllBytes();
			((jakarta.servlet.http.HttpServletResponse) res).setStatus(status);
			res.setContentType("application/json");
			res.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
		};
	}

	@ParameterizedTest
	@ValueSource(strings = {"/css/app.css", "/images/logo.png", "/favicon.ico"})
	@DisplayName("제외 경로는 핸들러 조회나 로그 저장 없이 그대로 통과시킨다")
	void excludedPathBypasses(String uri) throws Exception {
		request.setRequestURI(uri);
		FilterChain chain = mock(FilterChain.class);

		filter.doFilter(request, response, chain);

		verify(chain).doFilter(request, response);
		verifyNoInteractions(handlerMapping, factory);
	}

	@Test
	@DisplayName("제외 경로 목록이 비어 있으면 모든 경로를 로깅 대상으로 본다")
	void emptyExcludeList() throws Exception {
		ApiAccessLogFilter noExclude = new ApiAccessLogFilter(handlerMapping, factory, List.of());
		request.setRequestURI("/css/app.css");
		givenHandler("plain");

		noExclude.doFilter(request, response, mock(FilterChain.class));

		verify(factory).of(any());
	}

	@Test
	@DisplayName("기본 전략(실패 DETAIL)이면 요청/응답을 감싸서 체인에 넘기고, 응답 바디는 실제 응답으로 복사한다")
	void wrapsForDetailAndCopiesBody() throws Exception {
		givenHandler("plain");
		AtomicReference<ServletRequest> seenRequest = new AtomicReference<>();
		AtomicReference<ServletResponse> seenResponse = new AtomicReference<>();

		filter.doFilter(request, response, chainWriting(200, "{\"ok\":true}", seenRequest, seenResponse));

		assertThat(seenRequest.get()).isInstanceOf(ContentCachingRequestWrapper.class);
		assertThat(seenResponse.get()).isInstanceOf(ContentCachingResponseWrapper.class);
		assertThat(response.getContentAsString()).isEqualTo("{\"ok\":true}");
	}

	@Test
	@DisplayName("성공 응답이면 성공 레벨(SHORT)로 저장한다")
	void successUsesSuccessLevel() throws Exception {
		givenHandler("plain");

		filter.doFilter(request, response, chainWriting(200, "{}", new AtomicReference<>(), new AtomicReference<>()));

		verify(factory).of(ApiAccessLogLevel.SHORT);
		verify(service).saveApiAccessLog(any(), any(), any(), eq(true));
	}

	@Test
	@DisplayName("실패 응답이면 실패 레벨(DETAIL)로 저장한다")
	void failureUsesFailLevel() throws Exception {
		givenHandler("plain");

		filter.doFilter(request, response, chainWriting(500, "{}", new AtomicReference<>(), new AtomicReference<>()));

		verify(factory).of(ApiAccessLogLevel.DETAIL);
	}

	@Test
	@DisplayName("DETAIL이 필요 없는 전략이면 요청/응답을 감싸지 않는다")
	void doesNotWrapWhenNotNeeded() throws Exception {
		givenHandler("shortOnly");
		AtomicReference<ServletRequest> seenRequest = new AtomicReference<>();
		AtomicReference<ServletResponse> seenResponse = new AtomicReference<>();

		filter.doFilter(request, response, chainWriting(200, "{}", seenRequest, seenResponse));

		assertThat(seenRequest.get()).isNotInstanceOf(ContentCachingRequestWrapper.class);
		assertThat(seenResponse.get()).isNotInstanceOf(ContentCachingResponseWrapper.class);
		assertThat(response.getContentAsString()).isEqualTo("{}");
	}

	@Test
	@DisplayName("NONE 어노테이션이면 NONE 레벨로 처리한다")
	void noneAnnotation() throws Exception {
		givenHandler("silent");

		filter.doFilter(request, response, chainWriting(200, "{}", new AtomicReference<>(), new AtomicReference<>()));

		verify(factory).of(ApiAccessLogLevel.NONE);
	}

	@Test
	@DisplayName("핸들러를 찾지 못하면 NONE 레벨로 처리하고 요청은 정상 진행된다")
	void noHandler() throws Exception {
		when(handlerMapping.getHandler(any())).thenThrow(new IllegalStateException("no handler"));
		FilterChain chain = mock(FilterChain.class);

		filter.doFilter(request, response, chain);

		verify(chain).doFilter(request, response);
		verify(factory).of(ApiAccessLogLevel.NONE);
	}

	@Test
	@DisplayName("핸들러 매핑이 null을 반환해도 NONE 레벨로 처리한다")
	void handlerMappingReturnsNull() throws Exception {
		when(handlerMapping.getHandler(any())).thenReturn(null);

		filter.doFilter(request, response, mock(FilterChain.class));

		verify(factory).of(ApiAccessLogLevel.NONE);
	}

	@Test
	@DisplayName("요청 처리 후 LogContext를 비운다")
	void clearsLogContext() throws Exception {
		givenHandler("plain");
		FilterChain chain = (req, res) -> LogContext.setException(new RuntimeException("during-request"));

		filter.doFilter(request, response, chain);

		assertThat(LogContext.getStackTrace()).isEmpty();
	}

	@Test
	@DisplayName("요청 처리 중 처리되지 않은 예외는 그대로 전파하되, 로그는 남기지 않고 LogContext는 비운다")
	void unhandledExceptionPropagatesAndCleansUp() throws Exception {
		givenHandler("plain");
		FilterChain chain = (req, res) -> {
			LogContext.setException(new RuntimeException("during-request"));
			throw new IllegalStateException("unhandled");
		};

		assertThatThrownBy(() -> filter.doFilter(request, response, chain))
			.isInstanceOf(IllegalStateException.class)
			.hasMessage("unhandled");
		verifyNoInteractions(factory);
		assertThat(LogContext.getStackTrace()).isEmpty();
	}

	@Test
	@DisplayName("로그 저장이 실패해도 요청은 실패하지 않고 응답 바디가 전달되며 LogContext도 비워진다")
	void loggingFailureDoesNotBreakRequest() throws Exception {
		givenHandler("plain");
		when(service.saveApiAccessLog(any(), any(), any(), anyBoolean())).thenThrow(new RuntimeException("DB down"));
		FilterChain chain = (req, res) -> {
			LogContext.setException(new RuntimeException("during-request"));
			res.setContentType("application/json");
			res.getOutputStream().write("{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
		};

		assertThatCode(() -> filter.doFilter(request, response, chain)).doesNotThrowAnyException();
		assertThat(response.getContentAsString()).isEqualTo("{\"ok\":true}");
		assertThat(LogContext.getStackTrace()).isEmpty();
	}
}
