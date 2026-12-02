package io.github.inhyeokjo.ppapilog.autoconfigure;

import javax.sql.DataSource;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import lombok.RequiredArgsConstructor;

/**
 * 애플리케이션 시작 시 api_access_log 테이블을 생성한다.
 * 스크립트는 {@code create table if not exists}로 작성되어 있어 이미 테이블이 있으면 아무 일도 하지 않는다.
 */
@RequiredArgsConstructor
public class ApiAccessLogSchemaInitializer implements InitializingBean {

	private final DataSource dataSource;
	private final ResourceLoader resourceLoader;
	private final String schemaLocation;

	@Override
	public void afterPropertiesSet() {
		ResourceDatabasePopulator populator = new ResourceDatabasePopulator(resourceLoader.getResource(schemaLocation));
		populator.setSqlScriptEncoding("UTF-8");
		DatabasePopulatorUtils.execute(populator, dataSource);
	}
}
