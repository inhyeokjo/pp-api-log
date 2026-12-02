package io.github.inhyeokjo.ppapilog.domain;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ApiAccessLogRepository extends JpaRepository<ApiAccessLog, String> {
}
