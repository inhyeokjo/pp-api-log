package io.github.inhyeokjo.ppapilog.autoconfigure;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

class ApiAccessLogSchemaInitializerTest {

	@Test
	@DisplayName("기본 스키마 스크립트가 클래스패스에 포함되어 있고 테이블/인덱스를 멱등하게 생성한다")
	void defaultSchemaScriptExists() throws Exception {
		var resource = new DefaultResourceLoader().getResource(new ApiAccessLogProperties().getSchemaLocation());

		assertThat(resource.exists()).isTrue();
		String script = resource.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
		assertThat(script)
			.contains("create table if not exists api_access_log")
			.contains("create index if not exists idx_request_id");
	}

	@Test
	@DisplayName("스크립트 위치가 잘못되면 시작 시점에 실패한다 (조용히 넘어가지 않음)")
	void missingScriptFails() {
		ApiAccessLogSchemaInitializer initializer = new ApiAccessLogSchemaInitializer(
			mock(DataSource.class), new DefaultResourceLoader(), "classpath:does-not-exist.sql");

		assertThatThrownBy(initializer::afterPropertiesSet).isInstanceOf(Exception.class);
	}

	@Test
	@DisplayName("감지기는 ApiAccessLogSchemaInitializer를 DB 초기화 빈 타입으로 알려준다")
	void detectorBeanTypes() {
		assertThat(new ApiAccessLogSchemaInitializerDetector().getDatabaseInitializerBeanTypes())
			.containsExactly(ApiAccessLogSchemaInitializer.class);
	}
}
