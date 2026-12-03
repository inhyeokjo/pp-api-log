package io.github.inhyeokjo.ppapilog.config;

import static org.assertj.core.api.Assertions.*;

import java.lang.reflect.Method;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerMethod;

import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogLevel;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogging;

class ApiAccessLogStrategyTest {

	@RestController
	static class SampleRestController {
		@ApiAccessLogging(successLogLevel = ApiAccessLogLevel.NONE, failLogLevel = ApiAccessLogLevel.SHORT)
		public void annotated() {
		}

		@ApiAccessLogging
		public void annotatedWithDefaults() {
		}

		public void plain() {
		}
	}

	@Controller
	static class SampleViewController {
		public String view() {
			return "view";
		}

		@ResponseBody
		public String body() {
			return "body";
		}
	}

	@Controller
	@ResponseBody
	static class ClassLevelResponseBodyController {
		public String body() {
			return "body";
		}
	}

	/** 생성자가 private이라 임의 조합의 전략을 만들기 위해 리플렉션을 사용한다 */
	private static ApiAccessLogStrategy strategy(ApiAccessLogLevel success, ApiAccessLogLevel fail) throws Exception {
		var constructor = ApiAccessLogStrategy.class.getDeclaredConstructor(ApiAccessLogLevel.class, ApiAccessLogLevel.class, boolean.class);
		constructor.setAccessible(true);
		return constructor.newInstance(success, fail, true);
	}

	private static HandlerMethod handlerMethod(Object bean, String methodName) throws NoSuchMethodException {
		Method method = bean.getClass().getMethod(methodName);
		return new HandlerMethod(bean, method);
	}

	@Nested
	@DisplayName("of(handler)")
	class Of {

		@Test
		@DisplayName("@ApiAccessLogging에 지정한 성공/실패 레벨을 사용한다")
		void usesAnnotationLevels() throws Exception {
			ApiAccessLogStrategy strategy = ApiAccessLogStrategy.of(handlerMethod(new SampleRestController(), "annotated"));

			assertThat(strategy.getSuccessLogLevel()).isEqualTo(ApiAccessLogLevel.NONE);
			assertThat(strategy.getFailLogLevel()).isEqualTo(ApiAccessLogLevel.SHORT);
		}

		@Test
		@DisplayName("어노테이션 속성을 생략하면 성공 SHORT, 실패 DETAIL이다")
		void annotationDefaults() throws Exception {
			ApiAccessLogStrategy strategy = ApiAccessLogStrategy.of(handlerMethod(new SampleRestController(), "annotatedWithDefaults"));

			assertThat(strategy.getSuccessLogLevel()).isEqualTo(ApiAccessLogLevel.SHORT);
			assertThat(strategy.getFailLogLevel()).isEqualTo(ApiAccessLogLevel.DETAIL);
		}

		@Test
		@DisplayName("어노테이션이 없으면 기본 전략(성공 SHORT, 실패 DETAIL)을 사용한다")
		void defaultWhenNotAnnotated() throws Exception {
			ApiAccessLogStrategy strategy = ApiAccessLogStrategy.of(handlerMethod(new SampleRestController(), "plain"));

			assertThat(strategy.getSuccessLogLevel()).isEqualTo(ApiAccessLogLevel.SHORT);
			assertThat(strategy.getFailLogLevel()).isEqualTo(ApiAccessLogLevel.DETAIL);
		}

		@Test
		@DisplayName("@RestController는 REST로 판단한다 (@ResponseBody 메타 어노테이션)")
		void restControllerIsRest() throws Exception {
			assertThat(ApiAccessLogStrategy.of(handlerMethod(new SampleRestController(), "plain")).isRest()).isTrue();
		}

		@Test
		@DisplayName("@Controller의 일반 메서드는 REST가 아니다")
		void viewControllerIsNotRest() throws Exception {
			assertThat(ApiAccessLogStrategy.of(handlerMethod(new SampleViewController(), "view")).isRest()).isFalse();
		}

		@Test
		@DisplayName("@Controller라도 메서드에 @ResponseBody가 있으면 REST다")
		void methodLevelResponseBodyIsRest() throws Exception {
			assertThat(ApiAccessLogStrategy.of(handlerMethod(new SampleViewController(), "body")).isRest()).isTrue();
		}

		@Test
		@DisplayName("클래스에 @ResponseBody가 있으면 REST다")
		void classLevelResponseBodyIsRest() throws Exception {
			assertThat(ApiAccessLogStrategy.of(handlerMethod(new ClassLevelResponseBodyController(), "body")).isRest()).isTrue();
		}

		@Test
		@DisplayName("HandlerMethod가 아닌 핸들러는 기본 전략 + REST로 취급한다")
		void nonHandlerMethod() {
			ApiAccessLogStrategy strategy = ApiAccessLogStrategy.of(new Object());

			assertThat(strategy.getSuccessLogLevel()).isEqualTo(ApiAccessLogLevel.SHORT);
			assertThat(strategy.getFailLogLevel()).isEqualTo(ApiAccessLogLevel.DETAIL);
			assertThat(strategy.isRest()).isTrue();
		}
	}

	@Test
	@DisplayName("NONE 전략은 성공/실패 모두 NONE이다")
	void noneStrategy() {
		ApiAccessLogStrategy strategy = ApiAccessLogStrategy.getNoneStrategy();

		assertThat(strategy.getSuccessLogLevel()).isEqualTo(ApiAccessLogLevel.NONE);
		assertThat(strategy.getFailLogLevel()).isEqualTo(ApiAccessLogLevel.NONE);
		assertThat(strategy.needWrap()).isFalse();
	}

	@ParameterizedTest(name = "success={0}, fail={1} -> needWrap={2}")
	@CsvSource({
		"DETAIL, DETAIL, true",
		"DETAIL, SHORT, true",
		"SHORT, DETAIL, true",
		"NONE, DETAIL, true",
		"SHORT, SHORT, false",
		"SHORT, NONE, false",
		"NONE, NONE, false",
	})
	@DisplayName("성공/실패 중 하나라도 DETAIL이면 요청/응답을 감싸야 한다")
	void needWrap(ApiAccessLogLevel success, ApiAccessLogLevel fail, boolean expected) throws Exception {
		ApiAccessLogStrategy strategy = strategy(success, fail);

		assertThat(strategy.needWrap()).isEqualTo(expected);
	}

	@ParameterizedTest(name = "status={0} -> {1}")
	@CsvSource({
		"200, NONE",
		"201, NONE",
		"302, NONE",
		"399, NONE",
		"400, DETAIL",
		"404, DETAIL",
		"500, DETAIL",
	})
	@DisplayName("응답 코드 400 미만은 성공 레벨, 400 이상은 실패 레벨을 사용한다")
	void finalLogLevel(int status, ApiAccessLogLevel expected) throws Exception {
		ApiAccessLogStrategy strategy = strategy(ApiAccessLogLevel.NONE, ApiAccessLogLevel.DETAIL);
		MockHttpServletResponse response = new MockHttpServletResponse();
		response.setStatus(status);

		assertThat(strategy.getFinalLogLevel(response)).isEqualTo(expected);
	}
}
