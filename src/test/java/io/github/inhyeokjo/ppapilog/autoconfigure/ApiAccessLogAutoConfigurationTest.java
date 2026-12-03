package io.github.inhyeokjo.ppapilog.autoconfigure;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.sql.init.dependency.DatabaseInitializerDetector;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.io.support.SpringFactoriesLoader;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import io.github.inhyeokjo.ppapilog.application.ApiAccessLogService;
import io.github.inhyeokjo.ppapilog.application.ApiAccessLogServiceFactory;
import io.github.inhyeokjo.ppapilog.application.impl.DetailApiAccessLogService;
import io.github.inhyeokjo.ppapilog.application.impl.NoApiAccessLogService;
import io.github.inhyeokjo.ppapilog.application.impl.ShortApiAccessLogService;
import io.github.inhyeokjo.ppapilog.config.ApiAccessLogFilter;
import io.github.inhyeokjo.ppapilog.config.ExceptionStoreAspect;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogRepository;

/**
 * JPA/DB 없이 자동 설정의 조건과 빈 등록만 검증한다.
 * (실제 DB 연동과 테이블 생성은 ApiAccessLogIntegrationTest에서 검증)
 */
class ApiAccessLogAutoConfigurationTest {

	private final WebApplicationContextRunner webRunner = new WebApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(ApiAccessLogAutoConfiguration.class))
		.withBean(ApiAccessLogRepository.class, () -> mock(ApiAccessLogRepository.class))
		.withBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class, () -> mock(RequestMappingHandlerMapping.class));

	@Test
	@DisplayName("서블릿 웹 애플리케이션이면 서비스, 팩토리, 애스펙트, 필터를 등록한다")
	void registersBeans() {
		webRunner.run(context -> {
			assertThat(context).hasNotFailed();
			assertThat(context).hasSingleBean(DetailApiAccessLogService.class);
			assertThat(context).hasSingleBean(ShortApiAccessLogService.class);
			assertThat(context).hasSingleBean(NoApiAccessLogService.class);
			assertThat(context.getBeansOfType(ApiAccessLogService.class)).hasSize(3);
			assertThat(context).hasSingleBean(ApiAccessLogServiceFactory.class);
			assertThat(context).hasSingleBean(ExceptionStoreAspect.class);
			assertThat(context).hasSingleBean(ApiAccessLogProperties.class);

			FilterRegistrationBean<?> registration = context.getBean("apiAccessLogFilter", FilterRegistrationBean.class);
			assertThat(registration.getFilter()).isInstanceOf(ApiAccessLogFilter.class);
			assertThat(registration.getOrder()).isZero();
		});
	}

	@Test
	@DisplayName("자기 패키지를 AutoConfigurationPackages에 추가해 엔티티/리포지토리가 스캔되게 한다")
	void registersAutoConfigurationPackage() {
		webRunner.run(context ->
			assertThat(AutoConfigurationPackages.get(context.getBeanFactory())).contains("io.github.inhyeokjo.ppapilog.domain"));
	}

	@Test
	@DisplayName("api-access-log.enabled=false면 아무 빈도 등록하지 않는다")
	void disabled() {
		webRunner.withPropertyValues("api-access-log.enabled=false").run(context -> {
			assertThat(context).hasNotFailed();
			assertThat(context).doesNotHaveBean(ApiAccessLogServiceFactory.class);
			assertThat(context).doesNotHaveBean(ExceptionStoreAspect.class);
			assertThat(context).doesNotHaveBean("apiAccessLogFilter");
			assertThat(context).doesNotHaveBean(ApiAccessLogSchemaInitializer.class);
		});
	}

	@Test
	@DisplayName("웹 애플리케이션이 아니면 등록하지 않는다")
	void notWebApplication() {
		new ApplicationContextRunner()
			.withConfiguration(AutoConfigurations.of(ApiAccessLogAutoConfiguration.class))
			.withBean(ApiAccessLogRepository.class, () -> mock(ApiAccessLogRepository.class))
			.run(context -> {
				assertThat(context).hasNotFailed();
				assertThat(context).doesNotHaveBean(ApiAccessLogServiceFactory.class);
				assertThat(context).doesNotHaveBean("apiAccessLogFilter");
			});
	}

	@Test
	@DisplayName("설정값(filter-order, exclude-path-prefixes 등)을 바인딩한다")
	void bindsProperties() {
		webRunner.withPropertyValues(
			"api-access-log.filter-order=-100",
			"api-access-log.exclude-path-prefixes=/static,/actuator",
			"api-access-log.schema-location=classpath:custom/schema.sql"
		).run(context -> {
			ApiAccessLogProperties properties = context.getBean(ApiAccessLogProperties.class);
			assertThat(properties.getExcludePathPrefixes()).containsExactly("/static", "/actuator");
			assertThat(properties.getSchemaLocation()).isEqualTo("classpath:custom/schema.sql");
			assertThat(context.getBean("apiAccessLogFilter", FilterRegistrationBean.class).getOrder()).isEqualTo(-100);
		});
	}

	@Test
	@DisplayName("설정이 없으면 기본값을 사용한다")
	void defaultProperties() {
		webRunner.run(context -> {
			ApiAccessLogProperties properties = context.getBean(ApiAccessLogProperties.class);
			assertThat(properties.isEnabled()).isTrue();
			assertThat(properties.isInitializeSchema()).isTrue();
			assertThat(properties.getFilterOrder()).isZero();
			assertThat(properties.getExcludePathPrefixes()).containsExactly("/css", "/images", "/favicon.ico");
			assertThat(properties.getSchemaLocation()).isEqualTo("classpath:api-access-log/schema-mariadb.sql");
		});
	}

	@Test
	@DisplayName("사용자가 ApiAccessLogServiceFactory를 직접 등록하면 그것을 사용한다")
	void userDefinedFactoryWins() {
		ApiAccessLogServiceFactory custom = new ApiAccessLogServiceFactory(List.of());
		webRunner.withBean(ApiAccessLogServiceFactory.class, () -> custom).run(context -> {
			assertThat(context).hasSingleBean(ApiAccessLogServiceFactory.class);
			assertThat(context.getBean(ApiAccessLogServiceFactory.class)).isSameAs(custom);
		});
	}

	@Test
	@DisplayName("DataSource가 없으면 스키마 초기화 빈을 등록하지 않는다")
	void noInitializerWithoutDataSource() {
		webRunner.run(context -> assertThat(context).doesNotHaveBean(ApiAccessLogSchemaInitializer.class));
	}

	@Test
	@DisplayName("initialize-schema=false면 DataSource가 있어도 스키마 초기화 빈을 등록하지 않는다")
	void initializerDisabled() {
		webRunner
			.withBean(DataSource.class, () -> mock(DataSource.class))
			.withPropertyValues("api-access-log.initialize-schema=false")
			.run(context -> {
				assertThat(context).hasNotFailed();
				assertThat(context).doesNotHaveBean(ApiAccessLogSchemaInitializer.class);
			});
	}

	@Test
	@DisplayName("AutoConfiguration.imports에 자동 설정 클래스가 등록되어 있다")
	void registeredInImportsFile() {
		List<String> candidates = ImportCandidates.load(AutoConfiguration.class, getClass().getClassLoader()).getCandidates();

		assertThat(candidates).contains(ApiAccessLogAutoConfiguration.class.getName());
	}

	@Test
	@DisplayName("spring.factories에 DB 초기화 감지기가 등록되어 JPA보다 먼저 테이블이 생성된다")
	void registeredDatabaseInitializerDetector() {
		List<String> detectors = SpringFactoriesLoader.forDefaultResourceLocation(getClass().getClassLoader())
			.load(DatabaseInitializerDetector.class)
			.stream()
			.map(detector -> detector.getClass().getName())
			.toList();

		assertThat(detectors).contains(ApiAccessLogSchemaInitializerDetector.class.getName());
	}
}
