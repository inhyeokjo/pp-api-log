package io.github.inhyeokjo.ppapilog.support;

import static org.assertj.core.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.util.StreamUtils;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

class HttpServletUtilsTest {

	private static ContentCachingRequestWrapper consumedRequest(String contentType, byte[] body) throws IOException {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/test");
		if (contentType != null) {
			request.setContentType(contentType);
		}
		request.setContent(body);
		ContentCachingRequestWrapper wrapper = HttpServletUtils.wrapRequest(request);
		// ContentCachingRequestWrapper는 실제로 읽힌 바디만 캐싱하므로 컨트롤러가 읽은 것처럼 소비한다
		StreamUtils.copyToByteArray(wrapper.getInputStream());
		return wrapper;
	}

	private static ContentCachingResponseWrapper writtenResponse(String contentType, byte[] body) throws IOException {
		ContentCachingResponseWrapper wrapper = HttpServletUtils.wrapResponse(new MockHttpServletResponse());
		if (contentType != null) {
			wrapper.setContentType(contentType);
		}
		wrapper.getOutputStream().write(body);
		return wrapper;
	}

	@Nested
	@DisplayName("wrap / unwrap")
	class Wrapping {

		@Test
		@DisplayName("이미 감싼 요청은 다시 감싸지 않는다")
		void wrapRequestIsIdempotent() {
			ContentCachingRequestWrapper wrapped = HttpServletUtils.wrapRequest(new MockHttpServletRequest());

			assertThat(HttpServletUtils.wrapRequest(wrapped)).isSameAs(wrapped);
		}

		@Test
		@DisplayName("이미 감싼 응답은 다시 감싸지 않는다")
		void wrapResponseIsIdempotent() {
			ContentCachingResponseWrapper wrapped = HttpServletUtils.wrapResponse(new MockHttpServletResponse());

			assertThat(HttpServletUtils.wrapResponse(wrapped)).isSameAs(wrapped);
		}

		@Test
		@DisplayName("unwrap하면 캐싱된 응답 바디가 실제 응답으로 복사된다")
		void unwrapCopiesBody() throws IOException {
			MockHttpServletResponse original = new MockHttpServletResponse();
			ContentCachingResponseWrapper wrapper = HttpServletUtils.wrapResponse(original);
			wrapper.getOutputStream().write("hello".getBytes(StandardCharsets.UTF_8));

			assertThat(original.getContentAsString()).isEmpty();

			HttpServletUtils.unwrap(wrapper);

			assertThat(original.getContentAsString()).isEqualTo("hello");
		}

		@Test
		@DisplayName("감싸지 않은 응답을 unwrap해도 아무 일도 일어나지 않는다")
		void unwrapPlainResponseIsNoop() throws IOException {
			MockHttpServletResponse response = new MockHttpServletResponse();
			response.getWriter().write("plain");

			HttpServletUtils.unwrap(response);

			assertThat(response.getContentAsString()).isEqualTo("plain");
		}
	}

	@Nested
	@DisplayName("extractBody(request)")
	class RequestBody {

		@Test
		@DisplayName("읽힌 JSON 바디를 UTF-8 문자열로 반환한다")
		void json() throws IOException {
			String json = "{\"name\":\"홍길동\"}";

			ContentCachingRequestWrapper request = consumedRequest("application/json", json.getBytes(StandardCharsets.UTF_8));

			assertThat(HttpServletUtils.extractBody(request)).isEqualTo(json);
		}

		@ParameterizedTest
		@ValueSource(strings = {
			"text/plain",
			"text/html;charset=UTF-8",
			"application/json;charset=UTF-8",
			"application/xml",
			"application/x-www-form-urlencoded",
			"application/vnd.api+json",
			"application/atom+xml",
			"multipart/form-data; boundary=abc",
		})
		@DisplayName("텍스트 계열 Content-Type은 바디를 그대로 남긴다")
		void visibleTypes(String contentType) throws IOException {
			ContentCachingRequestWrapper request = consumedRequest(contentType, "visible".getBytes(StandardCharsets.UTF_8));

			assertThat(HttpServletUtils.extractBody(request)).isEqualTo("visible");
		}

		@ParameterizedTest
		@ValueSource(strings = {"image/png", "application/octet-stream", "application/pdf"})
		@DisplayName("바이너리 Content-Type은 바이트 수만 남긴다")
		void binaryTypes(String contentType) throws IOException {
			ContentCachingRequestWrapper request = consumedRequest(contentType, new byte[] {1, 2, 3, 4, 5});

			assertThat(HttpServletUtils.extractBody(request)).isEqualTo("[5 bytes content]");
		}

		@Test
		@DisplayName("바디가 없으면 빈 문자열을 반환한다")
		void emptyBody() throws IOException {
			ContentCachingRequestWrapper request = consumedRequest("application/json", new byte[0]);

			assertThat(HttpServletUtils.extractBody(request)).isEmpty();
		}

		@Test
		@DisplayName("아직 읽히지 않은 바디는 캐싱되지 않아 빈 문자열이다")
		void unreadBody() {
			MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/test");
			request.setContentType("application/json");
			request.setContent("{}".getBytes(StandardCharsets.UTF_8));

			assertThat(HttpServletUtils.extractBody(HttpServletUtils.wrapRequest(request))).isEmpty();
		}

		@Test
		@DisplayName("Content-Type 헤더 없이 바디가 있어도 예외 없이 처리한다")
		void bodyWithoutContentType() throws IOException {
			ContentCachingRequestWrapper request = consumedRequest(null, "raw".getBytes(StandardCharsets.UTF_8));

			// 내용을 알 수 없으므로 바이너리처럼 크기만 남긴다
			assertThat(HttpServletUtils.extractBody(request)).isEqualTo("[3 bytes content]");
		}

		@Test
		@DisplayName("잘못된 형식의 Content-Type이 와도 예외 없이 처리한다")
		void malformedContentType() throws IOException {
			ContentCachingRequestWrapper request = consumedRequest("not-a-media-type", "raw".getBytes(StandardCharsets.UTF_8));

			// 내용을 알 수 없으므로 바이너리처럼 크기만 남긴다
			assertThat(HttpServletUtils.extractBody(request)).isEqualTo("[3 bytes content]");
		}
	}

	@Nested
	@DisplayName("extractBody(response)")
	class ResponseBody {

		@Test
		@DisplayName("작성된 JSON 응답 바디를 반환한다")
		void json() throws IOException {
			ContentCachingResponseWrapper response = writtenResponse("application/json", "{\"ok\":true}".getBytes(StandardCharsets.UTF_8));

			assertThat(HttpServletUtils.extractBody(response)).isEqualTo("{\"ok\":true}");
		}

		@Test
		@DisplayName("바이너리 응답은 바이트 수만 남긴다")
		void binary() throws IOException {
			ContentCachingResponseWrapper response = writtenResponse("image/png", new byte[10]);

			assertThat(HttpServletUtils.extractBody(response)).isEqualTo("[10 bytes content]");
		}

		@Test
		@DisplayName("감싸지 않은 응답은 캐싱된 내용이 없어 빈 문자열이다")
		void unwrappedResponse() throws IOException {
			MockHttpServletResponse response = new MockHttpServletResponse();
			response.setContentType("application/json");
			response.getWriter().write("{}");

			assertThat(HttpServletUtils.extractBody(response)).isEmpty();
		}

		@Test
		@DisplayName("Content-Type 없이 바디를 쓴 응답도 예외 없이 처리한다")
		void bodyWithoutContentType() throws IOException {
			ContentCachingResponseWrapper response = writtenResponse(null, "raw".getBytes(StandardCharsets.UTF_8));

			assertThat(HttpServletUtils.extractBody(response)).isEqualTo("[3 bytes content]");
		}
	}

	@Nested
	@DisplayName("extractHeader")
	class Header {

		@Test
		@DisplayName("요청 헤더를 '이름 : 값' 형식으로 줄마다 남긴다")
		void requestHeaders() {
			MockHttpServletRequest request = new MockHttpServletRequest();
			request.addHeader("X-Custom", "a");
			request.addHeader("Accept", "application/json");

			String header = HttpServletUtils.extractHeader(request);

			assertThat(header).contains("X-Custom : a\n").contains("Accept : application/json\n");
		}

		@Test
		@DisplayName("응답 헤더를 '이름 : 값' 형식으로 줄마다 남긴다")
		void responseHeaders() {
			MockHttpServletResponse response = new MockHttpServletResponse();
			response.addHeader("X-Trace", "t-1");
			response.setContentType("application/json");

			String header = HttpServletUtils.extractHeader(response);

			assertThat(header).contains("X-Trace : t-1\n").contains("Content-Type : application/json\n");
		}

		@Test
		@DisplayName("헤더가 없으면 빈 문자열이다")
		void noHeaders() {
			assertThat(HttpServletUtils.extractHeader(new MockHttpServletRequest())).isEmpty();
			assertThat(HttpServletUtils.extractHeader(new MockHttpServletResponse())).isEmpty();
		}
	}

	@ParameterizedTest(name = "status={0} -> success={1}")
	@CsvSource({"100, true", "200, true", "304, true", "399, true", "400, false", "401, false", "500, false", "503, false"})
	@DisplayName("isSuccess는 400 미만이면 true다")
	void isSuccess(int status, boolean expected) {
		MockHttpServletResponse response = new MockHttpServletResponse();
		response.setStatus(status);

		assertThat(HttpServletUtils.isSuccess(response)).isEqualTo(expected);
	}
}
