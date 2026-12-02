package io.github.inhyeokjo.ppapilog.autoconfigure;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ConfigurationProperties(prefix = "api-access-log")
public class ApiAccessLogProperties {

	/**
	 * Access Log 기능 사용 여부.
	 */
	private boolean enabled = true;

	/**
	 * 로그를 남기지 않을 URI prefix 목록.
	 */
	private List<String> excludePathPrefixes = new ArrayList<>(List.of("/css", "/images", "/favicon.ico"));

	/**
	 * ApiAccessLogFilter의 필터 순서.
	 */
	private int filterOrder = 0;

	/**
	 * 애플리케이션 시작 시 api_access_log 테이블 생성 여부.
	 */
	private boolean initializeSchema = true;

	/**
	 * 테이블 생성에 사용할 스크립트 위치.
	 */
	private String schemaLocation = "classpath:api-access-log/schema-mariadb.sql";
}
