package io.github.inhyeokjo.ppapilog.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.inhyeokjo.ppapilog.application.impl.DetailApiAccessLogService;
import io.github.inhyeokjo.ppapilog.application.impl.NoApiAccessLogService;
import io.github.inhyeokjo.ppapilog.application.impl.ShortApiAccessLogService;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogLevel;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogRepository;

class ApiAccessLogServiceFactoryTest {

	private final ApiAccessLogRepository repository = mock(ApiAccessLogRepository.class);

	private final ApiAccessLogServiceFactory factory = new ApiAccessLogServiceFactory(List.of(
		new DetailApiAccessLogService(repository),
		new ShortApiAccessLogService(repository),
		new NoApiAccessLogService()
	));

	@Test
	@DisplayName("DETAIL 레벨에는 DetailApiAccessLogService를 반환한다")
	void detail() {
		assertThat(factory.of(ApiAccessLogLevel.DETAIL)).isInstanceOf(DetailApiAccessLogService.class);
	}

	@Test
	@DisplayName("SHORT 레벨에는 ShortApiAccessLogService를 반환한다")
	void shortLevel() {
		assertThat(factory.of(ApiAccessLogLevel.SHORT)).isInstanceOf(ShortApiAccessLogService.class);
	}

	@Test
	@DisplayName("NONE 레벨에는 NoApiAccessLogService를 반환한다")
	void none() {
		assertThat(factory.of(ApiAccessLogLevel.NONE)).isInstanceOf(NoApiAccessLogService.class);
	}

	@ParameterizedTest
	@EnumSource(ApiAccessLogLevel.class)
	@DisplayName("모든 로그 레벨에 대응하는 서비스가 정확히 하나씩 존재한다")
	void everyLevelHasExactlyOneService(ApiAccessLogLevel level) {
		List<ApiAccessLogService> services = List.of(
			new DetailApiAccessLogService(repository),
			new ShortApiAccessLogService(repository),
			new NoApiAccessLogService()
		);

		assertThat(services).filteredOn(service -> service.isAdapted(level)).hasSize(1);
	}

	@Test
	@DisplayName("대응하는 서비스가 없으면 레벨 이름을 담은 IllegalStateException을 던진다")
	void noMatchingService() {
		ApiAccessLogServiceFactory emptyFactory = new ApiAccessLogServiceFactory(List.of());

		assertThatThrownBy(() -> emptyFactory.of(ApiAccessLogLevel.DETAIL))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("DETAIL");
	}
}
