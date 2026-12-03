package io.github.inhyeokjo.ppapilog.domain;

import static org.assertj.core.api.Assertions.*;

import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LogContextTest {

	@AfterEach
	void tearDown() {
		LogContext.clear();
	}

	@Test
	@DisplayName("저장된 예외가 없으면 빈 문자열을 반환한다")
	void emptyWhenNoException() {
		assertThat(LogContext.getStackTrace()).isEmpty();
	}

	@Test
	@DisplayName("저장된 예외의 스택 트레이스(예외 타입, 메시지, cause)를 반환한다")
	void returnsStackTrace() {
		LogContext.setException(new IllegalStateException("outer", new IllegalArgumentException("inner-cause")));

		String stackTrace = LogContext.getStackTrace();

		assertThat(stackTrace)
			.contains("java.lang.IllegalStateException: outer")
			.contains("Caused by: java.lang.IllegalArgumentException: inner-cause")
			.contains(LogContextTest.class.getName());
	}

	@Test
	@DisplayName("clear 후에는 빈 문자열을 반환한다")
	void clear() {
		LogContext.setException(new RuntimeException("boom"));

		LogContext.clear();

		assertThat(LogContext.getStackTrace()).isEmpty();
	}

	@Test
	@DisplayName("마지막으로 저장한 예외로 덮어쓴다")
	void overwrite() {
		LogContext.setException(new RuntimeException("first"));
		LogContext.setException(new RuntimeException("second"));

		assertThat(LogContext.getStackTrace()).contains("second").doesNotContain("first");
	}

	@Test
	@DisplayName("스레드별로 분리되어 다른 스레드의 예외가 보이지 않는다")
	void threadIsolation() throws Exception {
		LogContext.setException(new RuntimeException("main-thread"));

		String otherThreadStackTrace = CompletableFuture.supplyAsync(LogContext::getStackTrace).get();

		assertThat(otherThreadStackTrace).isEmpty();
		assertThat(LogContext.getStackTrace()).contains("main-thread");
	}
}
