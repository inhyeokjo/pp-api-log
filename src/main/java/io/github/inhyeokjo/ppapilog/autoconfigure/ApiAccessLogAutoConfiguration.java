package io.github.inhyeokjo.ppapilog.autoconfigure;

import java.util.List;

import javax.sql.DataSource;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ResourceLoader;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import io.github.inhyeokjo.ppapilog.application.ApiAccessLogService;
import io.github.inhyeokjo.ppapilog.application.ApiAccessLogServiceFactory;
import io.github.inhyeokjo.ppapilog.application.impl.DetailApiAccessLogService;
import io.github.inhyeokjo.ppapilog.application.impl.NoApiAccessLogService;
import io.github.inhyeokjo.ppapilog.application.impl.ShortApiAccessLogService;
import io.github.inhyeokjo.ppapilog.config.ApiAccessLogFilter;
import io.github.inhyeokjo.ppapilog.config.ExceptionStoreAspect;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLog;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogRepository;

/**
 * 라이브러리를 의존성에 추가하는 것만으로 Access Log 기능이 동작하도록 하는 자동 설정.
 * <p>
 * {@link AutoConfigurationPackage}로 이 패키지를 등록해, 사용하는 프로젝트의 엔티티/리포지토리 스캔을
 * 덮어쓰지 않으면서 {@link ApiAccessLog} 엔티티와 {@link ApiAccessLogRepository}가 함께 스캔되도록 한다.
 */
@AutoConfiguration(
	after = DataSourceAutoConfiguration.class,
	before = {HibernateJpaAutoConfiguration.class, JpaRepositoriesAutoConfiguration.class}
)
@AutoConfigurationPackage(basePackageClasses = ApiAccessLog.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "api-access-log", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(ApiAccessLogProperties.class)
public class ApiAccessLogAutoConfiguration {

	@Bean
	@ConditionalOnBean(DataSource.class)
	@ConditionalOnProperty(prefix = "api-access-log", name = "initialize-schema", havingValue = "true", matchIfMissing = true)
	public ApiAccessLogSchemaInitializer apiAccessLogSchemaInitializer(DataSource dataSource, ResourceLoader resourceLoader,
		ApiAccessLogProperties properties) {
		return new ApiAccessLogSchemaInitializer(dataSource, resourceLoader, properties.getSchemaLocation());
	}

	@Bean
	public DetailApiAccessLogService detailApiAccessLogService(ApiAccessLogRepository apiAccessLogRepository) {
		return new DetailApiAccessLogService(apiAccessLogRepository);
	}

	@Bean
	public ShortApiAccessLogService shortApiAccessLogService(ApiAccessLogRepository apiAccessLogRepository) {
		return new ShortApiAccessLogService(apiAccessLogRepository);
	}

	@Bean
	public NoApiAccessLogService noApiAccessLogService() {
		return new NoApiAccessLogService();
	}

	@Bean
	@ConditionalOnMissingBean
	public ApiAccessLogServiceFactory apiAccessLogServiceFactory(List<ApiAccessLogService> apiAccessLogServices) {
		return new ApiAccessLogServiceFactory(apiAccessLogServices);
	}

	@Bean
	@ConditionalOnMissingBean
	public ExceptionStoreAspect exceptionStoreAspect() {
		return new ExceptionStoreAspect();
	}

	@Bean
	public FilterRegistrationBean<ApiAccessLogFilter> apiAccessLogFilter(
		@Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping requestMappingHandlerMapping,
		ApiAccessLogServiceFactory apiAccessLogServiceFactory,
		ApiAccessLogProperties properties) {
		ApiAccessLogFilter filter = new ApiAccessLogFilter(requestMappingHandlerMapping, apiAccessLogServiceFactory,
			List.copyOf(properties.getExcludePathPrefixes()));
		FilterRegistrationBean<ApiAccessLogFilter> registration = new FilterRegistrationBean<>(filter);
		registration.setOrder(properties.getFilterOrder());
		return registration;
	}
}
