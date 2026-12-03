# pp-api-log

`@ApiAccessLogging` 어노테이션으로 API 요청/응답을 `api_access_log` 테이블에 남기는 Spring Boot 3 라이브러리입니다.

## 설치

Gradle

```groovy
dependencies {
    implementation 'io.github.inhyeokjo:pp-api-log:0.1.1'
}
```

Maven

```xml
<dependency>
    <groupId>io.github.inhyeokjo</groupId>
    <artifactId>pp-api-log</artifactId>
    <version>0.1.1</version>
</dependency>
```

요구 사항: Java 17+, Spring Boot 3.x (Servlet 웹 애플리케이션 + Spring Data JPA)

의존성만 추가하면 AutoConfiguration으로 필터, 서비스, 엔티티, 리포지토리가 등록되고 시작 시 `api_access_log` 테이블이 생성됩니다(`create table if not exists`).

```java
@ApiAccessLogging(successLogLevel = ApiAccessLogLevel.NONE, failLogLevel = ApiAccessLogLevel.DETAIL)
@GetMapping("/health")
public String health() { ... }
```

어노테이션이 없는 핸들러는 기본값(성공 `SHORT`, 실패 `DETAIL`)으로 기록됩니다.

## 설정 (application.yml)

| 키 | 기본값 | 설명 |
|---|---|---|
| `api-access-log.enabled` | `true` | 기능 전체 사용 여부 |
| `api-access-log.exclude-path-prefixes` | `/css, /images, /favicon.ico` | 로그를 남기지 않을 URI prefix |
| `api-access-log.filter-order` | `0` | 필터 순서 |
| `api-access-log.initialize-schema` | `true` | 시작 시 테이블 생성 여부 (Flyway 등으로 직접 관리하면 `false`) |
| `api-access-log.schema-location` | `classpath:api-access-log/schema-mariadb.sql` | 테이블 생성 스크립트 |

## 참고

- `request_id`는 MDC의 `requestId` 값을 사용합니다. 이 값을 넣는 필터는 사용하는 프로젝트에서 이 필터보다 먼저 실행되게 등록해야 합니다.
- `stack_trace`는 `@ExceptionHandler` 메서드에 전달된 예외로 채워집니다.
- 기본 스키마 스크립트는 MariaDB 문법입니다. 다른 DB는 `schema-location`으로 스크립트를 바꿔 주세요.
- 사용하는 프로젝트에서 `@EnableJpaRepositories`/`@EntityScan`을 직접 선언하면 자동 스캔이 꺼지므로, `io.github.inhyeokjo.ppapilog.domain` 패키지를 직접 추가해야 합니다.

## 개발 / 배포

로컬 빌드 및 로컬 Maven 저장소 배포:

```bash
./gradlew publishToMavenLocal
```

Maven Central 배포에는 [Central Portal](https://central.sonatype.com) 계정(GitHub 계정으로 로그인하면 `io.github.inhyeokjo` 네임스페이스가 자동 인증됨)과 GPG 서명 키가 필요합니다.
아래 값을 `~/.gradle/gradle.properties`(저장소에 커밋하지 말 것) 또는 `ORG_GRADLE_PROJECT_` 접두사 환경 변수로 설정합니다.

```properties
mavenCentralUsername=<Central Portal 사용자 토큰 username>
mavenCentralPassword=<Central Portal 사용자 토큰 password>
signingInMemoryKey=<ASCII armored GPG 개인키>
signingInMemoryKeyPassword=<GPG 키 비밀번호>
```

```bash
./gradlew publishAndReleaseToMavenCentral
```

`build.gradle`의 `version`을 올린 뒤 배포합니다. Maven Central에 한 번 올라간 버전은 삭제하거나 덮어쓸 수 없습니다.

## License

Apache License 2.0
