package com.example.consumer;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MariaDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * 실제 MariaDB 컨테이너 위에서 "사용하는 쪽 애플리케이션"을 띄워 전체 흐름을 검증한다.
 * <ul>
 *   <li>라이브러리 기본 스키마 스크립트로 api_access_log 테이블이 생성되는지</li>
 *   <li>JPA(ddl-auto=validate)보다 먼저 테이블이 생성되는지 (초기화 순서)</li>
 *   <li>요청/응답이 레벨별로 올바르게 저장되는지</li>
 *   <li>사용하는 쪽의 엔티티/리포지토리 스캔과 spring.sql.init이 망가지지 않는지</li>
 * </ul>
 * Docker가 없으면 건너뛴다.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
	// 테이블은 Hibernate가 아니라 라이브러리 초기화기가 만들어야 하므로 validate로 검증만 한다
	"spring.jpa.hibernate.ddl-auto=validate",
	// 사용하는 쪽의 spring.sql.init이 라이브러리 때문에 꺼지지 않는지 함께 검증
	"spring.sql.init.mode=always",
	"spring.sql.init.schema-locations=classpath:consumer-schema.sql",
	"api-access-log.exclude-path-prefixes=/css,/images,/favicon.ico,/api/ignored",
})
@AutoConfigureMockMvc
class ApiAccessLogIntegrationTest {

	@Container
	static final MariaDBContainer<?> MARIADB = new MariaDBContainer<>("mariadb:11.4");

	@DynamicPropertySource
	static void datasource(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", MARIADB::getJdbcUrl);
		registry.add("spring.datasource.username", MARIADB::getUsername);
		registry.add("spring.datasource.password", MARIADB::getPassword);
	}

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	MemoRepository memoRepository;

	@BeforeEach
	void cleanUp() {
		jdbcTemplate.update("delete from api_access_log");
		memoRepository.deleteAll();
	}

	private List<Map<String, Object>> logs() {
		return jdbcTemplate.queryForList("select * from api_access_log order by access_log_id");
	}

	private Map<String, Object> singleLog() {
		List<Map<String, Object>> logs = logs();
		assertThat(logs).hasSize(1);
		return logs.get(0);
	}

	@Test
	@DisplayName("라이브러리 스키마 스크립트로 api_access_log 테이블과 인덱스가 생성된다")
	void tableCreatedByLibraryScript() {
		// 컬럼 코멘트는 라이브러리 스크립트에만 있으므로, Hibernate가 아닌 스크립트로 생성됐음을 보장한다
		String comment = jdbcTemplate.queryForObject(
			"select column_comment from information_schema.columns "
				+ "where table_schema = database() and table_name = 'api_access_log' and column_name = 'access_log_id'",
			String.class);
		Integer indexCount = jdbcTemplate.queryForObject(
			"select count(*) from information_schema.statistics "
				+ "where table_schema = database() and table_name = 'api_access_log' and index_name = 'idx_request_id'",
			Integer.class);

		assertThat(comment).isEqualTo("로그 고유 ID");
		assertThat(indexCount).isEqualTo(1);
	}

	@Test
	@DisplayName("어노테이션 없는 엔드포인트의 성공 요청은 SHORT 로그로 남는다")
	void successIsShortLog() throws Exception {
		mockMvc.perform(get("/api/ok")
				.header("X-Request-Id", "req-success")
				.header("User-Agent", "IntegrationTest")
				.header("X-Forwarded-For", "198.51.100.7"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.message").value("ok"));

		Map<String, Object> log = singleLog();
		assertThat(log.get("request_id")).isEqualTo("req-success");
		assertThat(log.get("method")).isEqualTo("GET");
		assertThat(log.get("uri")).isEqualTo("/api/ok");
		assertThat(log.get("response_code")).isEqualTo("200");
		assertThat(log.get("client_ip")).isEqualTo("198.51.100.7");
		assertThat(log.get("user_agent")).isEqualTo("IntegrationTest");
		assertThat(log.get("request_time")).isNotNull();
		assertThat((Long) log.get("execution_time")).isGreaterThanOrEqualTo(0L);
		// SHORT 로그는 헤더/바디/스택트레이스를 남기지 않는다
		assertThat(log.get("request_header")).isNull();
		assertThat(log.get("request_body")).isNull();
		assertThat(log.get("response_body")).isNull();
		assertThat(log.get("stack_trace")).isNull();
	}

	@Test
	@DisplayName("요청/응답을 감싸도 클라이언트는 응답 바디를 정상적으로 받는다")
	void responseBodyStillDelivered() throws Exception {
		mockMvc.perform(post("/api/echo")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"홍길동\",\"age\":30}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("홍길동"))
			.andExpect(jsonPath("$.age").value(30));
	}

	@Test
	@DisplayName("예외로 실패한 요청은 DETAIL 로그로 헤더, 바디, 스택트레이스까지 남는다")
	void failureWithExceptionIsDetailLog() throws Exception {
		mockMvc.perform(post("/api/fail")
				.header("X-Request-Id", "req-fail")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"bad\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("invalid input: bad"));

		Map<String, Object> log = singleLog();
		assertThat(log.get("request_id")).isEqualTo("req-fail");
		assertThat(log.get("response_code")).isEqualTo("400");
		assertThat((String) log.get("request_header")).containsIgnoringCase("content-type : application/json");
		assertThat(log.get("request_body")).isEqualTo("{\"name\":\"bad\"}");
		assertThat((String) log.get("response_header")).containsIgnoringCase("content-type");
		assertThat((String) log.get("response_body")).contains("invalid input: bad");
		// @ExceptionHandler로 전달된 예외가 애스펙트를 통해 저장된다
		assertThat((String) log.get("stack_trace"))
			.contains("java.lang.IllegalArgumentException: invalid input: bad")
			.contains("SampleController.fail");
	}

	@Test
	@DisplayName("예외 없이 실패한 요청은 스택트레이스가 비어 있다 (이전 요청의 예외가 새지 않음)")
	void failureWithoutExceptionHasNoStackTrace() throws Exception {
		mockMvc.perform(post("/api/fail").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"first\"}"))
			.andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/bad-request"))
			.andExpect(status().isBadRequest());

		List<Map<String, Object>> logs = logs();
		assertThat(logs).hasSize(2);
		assertThat((String) logs.get(0).get("stack_trace")).contains("invalid input: first");
		assertThat(logs.get(1).get("stack_trace")).isEqualTo("");
		assertThat((String) logs.get(1).get("response_body")).contains("no exception");
	}

	@Test
	@DisplayName("successLogLevel=DETAIL이면 성공 요청도 바디까지 남긴다")
	void detailOnSuccess() throws Exception {
		mockMvc.perform(post("/api/detail")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"item\":\"book\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.received.item").value("book"));

		Map<String, Object> log = singleLog();
		assertThat(log.get("response_code")).isEqualTo("200");
		assertThat(log.get("request_body")).isEqualTo("{\"item\":\"book\"}");
		assertThat((String) log.get("response_body")).contains("\"item\":\"book\"");
	}

	@Test
	@DisplayName("NONE으로 지정한 엔드포인트는 로그를 남기지 않는다")
	void noneIsNotLogged() throws Exception {
		mockMvc.perform(get("/api/silent")).andExpect(status().isOk());

		assertThat(logs()).isEmpty();
	}

	@Test
	@DisplayName("exclude-path-prefixes에 해당하는 경로는 로그를 남기지 않는다")
	void excludedPathIsNotLogged() throws Exception {
		mockMvc.perform(get("/api/ignored")).andExpect(status().isOk());
		mockMvc.perform(get("/css/app.css"));
		mockMvc.perform(get("/favicon.ico"));

		assertThat(logs()).isEmpty();
	}

	@Test
	@DisplayName("매핑된 핸들러가 없는 요청은 로그를 남기지 않는다")
	void unknownPathIsNotLogged() throws Exception {
		mockMvc.perform(get("/api/does-not-exist")).andExpect(status().isNotFound());

		assertThat(logs()).isEmpty();
	}

	@Test
	@DisplayName("사용하는 쪽의 엔티티/리포지토리와 spring.sql.init이 함께 정상 동작한다")
	void consumerJpaStillWorks() throws Exception {
		mockMvc.perform(post("/api/memos")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"content\":\"hello\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content").value("hello"));

		assertThat(memoRepository.findAll()).extracting(Memo::getContent).containsExactly("hello");
		assertThat(logs()).hasSize(1);
	}

	@Test
	@DisplayName("Content-Type 없이 바디를 보낸 실패 요청도 응답이 정상 전달되고 로그가 남는다")
	void bodyWithoutContentType() throws Exception {
		mockMvc.perform(post("/api/raw").content(new byte[] {1, 2, 3}))
			.andExpect(status().isBadRequest())
			.andExpect(content().string("rejected 3 bytes"));

		Map<String, Object> log = singleLog();
		assertThat(log.get("response_code")).isEqualTo("400");
	}
}
