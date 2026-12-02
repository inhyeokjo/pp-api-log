package io.github.inhyeokjo.ppapilog.autoconfigure;

import java.util.Set;

import org.springframework.boot.sql.init.dependency.AbstractBeansOfTypeDatabaseInitializerDetector;

/**
 * JPA(EntityManagerFactory) 등 DB를 사용하는 빈이 테이블 생성 이후에 초기화되도록
 * {@link ApiAccessLogSchemaInitializer}를 DB 초기화 빈으로 등록한다.
 */
public class ApiAccessLogSchemaInitializerDetector extends AbstractBeansOfTypeDatabaseInitializerDetector {

	@Override
	protected Set<Class<?>> getDatabaseInitializerBeanTypes() {
		return Set.of(ApiAccessLogSchemaInitializer.class);
	}
}
