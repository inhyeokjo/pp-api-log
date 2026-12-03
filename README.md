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

## 개발

```bash
./gradlew build              # 빌드 + 전체 테스트 (통합 테스트는 Docker 필요, 없으면 건너뜀)
./gradlew publishToMavenLocal  # 로컬 Maven 저장소(~/.m2)에 배포
```

PR과 `main` push마다 GitHub Actions(`ci.yml`)가 JDK 17/21에서 전체 테스트를 실행합니다.

## 릴리스

`v`로 시작하는 태그를 push하면 GitHub Actions(`release.yml`)가 테스트 후 Maven Central에 배포하고 공개까지 합니다.

1. `build.gradle`의 `version`을 올려 `main`에 merge합니다.
2. 같은 버전으로 태그를 만듭니다. GitHub에서 Release를 만들거나 아래처럼 push합니다.
   ```bash
   git tag v0.1.2 && git push origin v0.1.2
   ```
3. 태그와 `build.gradle`의 버전이 다르면 배포 전에 실패합니다.

Maven Central에 한 번 공개한 버전은 삭제하거나 덮어쓸 수 없습니다.

### 필요한 Repository secrets

Settings → Secrets and variables → Actions에 등록합니다.

| 이름 | 값 |
|---|---|
| `MAVEN_CENTRAL_USERNAME` | [Central Portal](https://central.sonatype.com) 사용자 토큰 username |
| `MAVEN_CENTRAL_PASSWORD` | Central Portal 사용자 토큰 password |
| `SIGNING_KEY` | ASCII armored GPG 비밀키 (`gpg --armor --export-secret-keys <KEY_ID>` 출력 전체) |
| `SIGNING_KEY_PASSWORD` | GPG 키 passphrase |

### 로컬에서 직접 배포하기

위 값을 `~/.gradle/gradle.properties`(저장소에 커밋하지 말 것)에 `mavenCentralUsername`, `mavenCentralPassword`, `signingInMemoryKey`, `signingInMemoryKeyPassword`로 설정한 뒤 실행합니다.

```bash
./gradlew publishAndReleaseToMavenCentral
```

## License

Apache License 2.0
