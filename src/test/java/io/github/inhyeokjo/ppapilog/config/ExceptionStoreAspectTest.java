package io.github.inhyeokjo.ppapilog.config;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.aspectj.lang.JoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import io.github.inhyeokjo.ppapilog.domain.LogContext;

class ExceptionStoreAspectTest {

	private final ExceptionStoreAspect aspect = new ExceptionStoreAspect();

	@AfterEach
	void tearDown() {
		LogContext.clear();
	}

	private static JoinPoint joinPointWithArgs(Object... args) {
		JoinPoint joinPoint = mock(JoinPoint.class);
		when(joinPoint.getArgs()).thenReturn(args);
		return joinPoint;
	}

	@Test
	@DisplayName("인자 중 예외를 LogContext에 저장한다")
	void storesThrowableArgument() {
		aspect.storeException(joinPointWithArgs(new MockHttpServletRequest(), new IllegalArgumentException("boom")));

		assertThat(LogContext.getStackTrace()).contains("IllegalArgumentException: boom");
	}

	@Test
	@DisplayName("Exception이 아닌 Error 같은 Throwable도 저장한다")
	void storesError() {
		aspect.storeException(joinPointWithArgs(new AssertionError("error-arg")));

		assertThat(LogContext.getStackTrace()).contains("AssertionError: error-arg");
	}

	@Test
	@DisplayName("예외 인자가 없으면 아무것도 저장하지 않는다")
	void ignoresNonThrowableArguments() {
		aspect.storeException(joinPointWithArgs("text", 1, new MockHttpServletRequest()));

		assertThat(LogContext.getStackTrace()).isEmpty();
	}

	@Test
	@DisplayName("null 인자가 있어도 실패하지 않는다")
	void handlesNullArguments() {
		aspect.storeException(joinPointWithArgs(null, new RuntimeException("after-null")));

		assertThat(LogContext.getStackTrace()).contains("after-null");
	}
}
