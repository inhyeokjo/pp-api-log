package io.github.inhyeokjo.ppapilog.application.impl;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import io.github.inhyeokjo.ppapilog.domain.ApiAccessLog;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogLevel;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogRepository;

class ApiAccessLogServiceImplTest {

	private ApiAccessLogRepository repository;
	private MockHttpServletRequest request;
	private MockHttpServletResponse response;
	private final LocalDateTime requestTime = LocalDateTime.now();

	@BeforeEach
	void setUp() {
		repository = mock(ApiAccessLogRepository.class);
		when(repository.save(any(ApiAccessLog.class))).thenAnswer(invocation -> invocation.getArgument(0));
		request = new MockHttpServletRequest("GET", "/api/test");
		response = new MockHttpServletResponse();
	}

	@Test
	@DisplayName("DetailApiAccessLogService는 DETAIL 로그를 만들어 저장한다")
	void detailSaves() {
		DetailApiAccessLogService service = new DetailApiAccessLogService(repository);

		ApiAccessLog saved = service.saveApiAccessLog(request, response, requestTime, true);

		ArgumentCaptor<ApiAccessLog> captor = ArgumentCaptor.forClass(ApiAccessLog.class);
		verify(repository).save(captor.capture());
		assertThat(saved).isSameAs(captor.getValue());
		// DETAIL 로그는 헤더/바디 필드가 채워진다 (빈 문자열이라도 null이 아님)
		assertThat(ReflectionTestUtils.getField(saved, "requestHeader")).isNotNull();
		assertThat(ReflectionTestUtils.getField(saved, "responseBody")).isNotNull();
	}

	@Test
	@DisplayName("ShortApiAccessLogService는 SHORT 로그를 만들어 저장한다")
	void shortSaves() {
		ShortApiAccessLogService service = new ShortApiAccessLogService(repository);

		ApiAccessLog saved = service.saveApiAccessLog(request, response, requestTime, true);

		verify(repository).save(saved);
		// SHORT 로그는 헤더/바디를 남기지 않는다
		assertThat(ReflectionTestUtils.getField(saved, "requestHeader")).isNull();
		assertThat(ReflectionTestUtils.getField(saved, "responseBody")).isNull();
	}

	@Test
	@DisplayName("NoApiAccessLogService는 저장소를 호출하지 않는다")
	void noneDoesNotSave() {
		NoApiAccessLogService service = new NoApiAccessLogService();

		ApiAccessLog result = service.saveApiAccessLog(request, response, requestTime, true);

		assertThat(result).isNotNull();
		verifyNoInteractions(repository);
	}

	@Test
	@DisplayName("각 서비스는 자기 레벨에만 대응한다")
	void isAdapted() {
		assertThat(new DetailApiAccessLogService(repository).isAdapted(ApiAccessLogLevel.DETAIL)).isTrue();
		assertThat(new DetailApiAccessLogService(repository).isAdapted(ApiAccessLogLevel.SHORT)).isFalse();
		assertThat(new DetailApiAccessLogService(repository).isAdapted(ApiAccessLogLevel.NONE)).isFalse();

		assertThat(new ShortApiAccessLogService(repository).isAdapted(ApiAccessLogLevel.SHORT)).isTrue();
		assertThat(new ShortApiAccessLogService(repository).isAdapted(ApiAccessLogLevel.DETAIL)).isFalse();
		assertThat(new ShortApiAccessLogService(repository).isAdapted(ApiAccessLogLevel.NONE)).isFalse();

		assertThat(new NoApiAccessLogService().isAdapted(ApiAccessLogLevel.NONE)).isTrue();
		assertThat(new NoApiAccessLogService().isAdapted(ApiAccessLogLevel.DETAIL)).isFalse();
		assertThat(new NoApiAccessLogService().isAdapted(ApiAccessLogLevel.SHORT)).isFalse();
	}
}
